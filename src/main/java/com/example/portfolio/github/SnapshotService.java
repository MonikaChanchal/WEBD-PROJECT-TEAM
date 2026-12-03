package com.example.portfolio.github;

import com.example.portfolio.entity.GitHubSnapshot;
import com.example.portfolio.exception.ApiException;
import com.example.portfolio.job.ProgressSink;
import com.example.portfolio.ranking.RankingService;
import com.example.portfolio.ranking.ScoredRepo;
import com.example.portfolio.repository.GitHubSnapshotRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Two cache layers in front of GitHub:
 *   1. Caffeine (Spring Cache "snapshots"), in memory
 *   2. github_snapshots table, survives restarts, treated as fresh for app.cache.snapshot-ttl-minutes
 * When GitHub cannot be reached, a stale database snapshot is served instead of failing.
 */
@Service
public class SnapshotService {
    private static final Logger log = LoggerFactory.getLogger(SnapshotService.class);
    public static final String CACHE = "snapshots";

    public record Result(SnapshotData data, boolean fromCache, String source) {}

    private final GitHubClient github;
    private final GitHubSnapshotRepository repo;
    private final CacheManager cacheManager;
    private final ObjectMapper mapper;
    private final RankingService ranking;
    private final int candidateCount;
    private final Duration ttl;

    public SnapshotService(GitHubClient github, GitHubSnapshotRepository repo, CacheManager cacheManager,
                           ObjectMapper mapper, RankingService ranking,
                           @Value("${app.github.candidate-count:12}") int candidateCount,
                           @Value("${app.cache.snapshot-ttl-minutes:30}") long ttlMinutes) {
        this.github = github;
        this.repo = repo;
        this.cacheManager = cacheManager;
        this.mapper = mapper;
        this.ranking = ranking;
        this.candidateCount = candidateCount;
        this.ttl = Duration.ofMinutes(ttlMinutes);
    }

    public Result get(String username, boolean forceRefresh, ProgressSink sink) {
        String key = username.toLowerCase(Locale.ROOT);
        Cache cache = cacheManager.getCache(CACHE);

        if (!forceRefresh) {
            SnapshotData mem = cache == null ? null : cache.get(key, SnapshotData.class);
            if (mem != null) {
                sink.emit("fetch", 70, "Using cached GitHub snapshot (memory)");
                return new Result(mem, true, "MEMORY");
            }
            Optional<GitHubSnapshot> db = repo.findByGithubUsername(key);
            if (db.isPresent() && Duration.between(db.get().getFetchedAt(), Instant.now()).compareTo(ttl) < 0) {
                SnapshotData d = read(db.get());
                if (d != null) {
                    if (cache != null) cache.put(key, d);
                    sink.emit("fetch", 70, "Using cached GitHub snapshot (database)");
                    return new Result(d, true, "DATABASE");
                }
            }
        }

        try {
            SnapshotData fresh = fetch(username, sink);
            persist(key, fresh);
            if (cache != null) cache.put(key, fresh);
            return new Result(fresh, false, "GITHUB");
        } catch (ApiException e) {
            boolean unreachable = e.getStatus() == HttpStatus.BAD_GATEWAY || e.getStatus() == HttpStatus.TOO_MANY_REQUESTS;
            if (unreachable) {
                Optional<GitHubSnapshot> stale = repo.findByGithubUsername(key);
                SnapshotData d = stale.map(this::read).orElse(null);
                if (d != null) {
                    log.warn("GitHub unavailable ({}), serving stale snapshot for {}", e.getMessage(), key);
                    sink.emit("fetch", 70, "GitHub unavailable, using the last saved snapshot");
                    if (cache != null) cache.put(key, d);
                    return new Result(d, true, "STALE");
                }
            }
            throw e;
        }
    }

    public void evictAll(boolean alsoDatabase) {
        Cache c = cacheManager.getCache(CACHE);
        if (c != null) c.clear();
        if (alsoDatabase) repo.deleteAll();
    }

    public long databaseSnapshotCount() {
        return repo.count();
    }

    private SnapshotData fetch(String username, ProgressSink sink) {
        sink.emit("fetch", 5, "Fetching GitHub profile for " + username);
        JsonNode u = github.user(username);

        List<RepoData> repos = github.repos(username,
                page -> sink.emit("fetch", Math.min(25, 10 + page * 3), "Fetching repositories (page " + page + ")"));
        sink.emit("fetch", 28, "Found " + repos.size() + " public repositories");

        // Pre-rank on metadata alone to decide which repos deserve the expensive README + language calls.
        List<ScoredRepo> pre = ranking.rank(repos, Instant.now());
        List<RepoData> candidates = new ArrayList<>();
        for (ScoredRepo s : pre) {
            if (candidates.size() >= candidateCount) break;
            candidates.add(s.repo());
        }

        Map<String, RepoData> enriched = new java.util.HashMap<>();
        String owner = u.path("login").asText(username);
        int i = 0;
        for (RepoData c : candidates) {
            i++;
            int pct = 30 + (int) Math.round(40.0 * i / Math.max(1, candidates.size()));
            sink.emit("fetch", pct, "Reading languages and README of " + c.name() + " (" + i + "/" + candidates.size() + ")");
            Map<String, Long> langs = github.languages(owner, c.name());
            String readme = github.readme(owner, c.name());
            enriched.put(c.name(), c.withDetails(langs, readme));
        }
        List<RepoData> all = new ArrayList<>();
        for (RepoData r : repos) all.add(enriched.getOrDefault(r.name(), r));

        return new SnapshotData(
                owner,
                GitHubClient.textOrNull(u, "name"),
                GitHubClient.textOrNull(u, "bio"),
                GitHubClient.textOrNull(u, "avatar_url"),
                GitHubClient.textOrNull(u, "html_url"),
                GitHubClient.textOrNull(u, "location"),
                GitHubClient.textOrNull(u, "blog"),
                GitHubClient.textOrNull(u, "company"),
                u.path("public_repos").asInt(),
                u.path("followers").asInt(),
                all,
                Instant.now());
    }

    private void persist(String key, SnapshotData data) {
        try {
            GitHubSnapshot s = repo.findByGithubUsername(key).orElseGet(GitHubSnapshot::new);
            s.setGithubUsername(key);
            s.setPayload(mapper.writeValueAsString(data));
            s.setRepoCount(data.repos().size());
            s.setFetchedAt(data.fetchedAt());
            repo.save(s);
        } catch (Exception e) {
            log.warn("Could not persist snapshot for {}: {}", key, e.getMessage());
        }
    }

    private SnapshotData read(GitHubSnapshot s) {
        try {
            return mapper.readValue(s.getPayload(), SnapshotData.class);
        } catch (Exception e) {
            log.warn("Corrupt snapshot for {}: {}", s.getGithubUsername(), e.getMessage());
            return null;
        }
    }
}
