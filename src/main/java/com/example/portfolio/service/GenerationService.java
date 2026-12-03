package com.example.portfolio.service;

import com.example.portfolio.ai.AiCopy;
import com.example.portfolio.ai.AiCopyService;
import com.example.portfolio.dto.Dtos.SyncReport;
import com.example.portfolio.exception.ApiException;
import com.example.portfolio.github.SnapshotService;
import com.example.portfolio.job.JobResult;
import com.example.portfolio.job.JobService;
import com.example.portfolio.ranking.RankingService;
import com.example.portfolio.ranking.ScoredRepo;
import com.example.portfolio.security.AuthUser;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Orchestrates: GitHub snapshot (cached) -> ranking -> AI copy (validated, offline fallback) -> save.
 * Runs inside a background job; the long network calls are deliberately outside any DB transaction.
 */
@Service
public class GenerationService {
    private static final Pattern GH_USER = Pattern.compile("^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})$");

    private final JobService jobs;
    private final SnapshotService snapshots;
    private final RankingService ranking;
    private final AiCopyService ai;
    private final PortfolioService portfolios;

    public GenerationService(JobService jobs, SnapshotService snapshots, RankingService ranking,
                             AiCopyService ai, PortfolioService portfolios) {
        this.jobs = jobs;
        this.snapshots = snapshots;
        this.ranking = ranking;
        this.ai = ai;
        this.portfolios = portfolios;
    }

    /** POST /api/portfolios/generate. If this creator already has this GitHub user, it becomes a resync. */
    public String startGenerate(AuthUser user, String githubUsername, String templateKey) {
        String gh = githubUsername == null ? "" : githubUsername.trim();
        if (gh.startsWith("@")) gh = gh.substring(1);
        if (!GH_USER.matcher(gh).matches()) throw ApiException.badRequest("Enter a valid GitHub username");
        final String username = gh;
        Optional<Long> existing = portfolios.findExistingId(user.id(), username);
        Long portfolioId = existing.orElse(null);
        return jobs.start(user.id(), portfolioId == null ? "generate" : "resync",
                sink -> run(user, portfolioId, username, templateKey, false, sink));
    }

    /** POST /api/portfolios/{id}/resync. refresh=true bypasses both cache layers. */
    public String startResync(AuthUser user, Long portfolioId, boolean refresh) {
        String username = portfolios.githubUsernameOf(portfolioId, user); // also checks access
        return jobs.start(user.id(), "resync",
                sink -> run(user, portfolioId, username, null, refresh, sink));
    }

    private JobResult run(AuthUser user, Long portfolioId, String username, String templateKey,
                          boolean refresh, com.example.portfolio.job.ProgressSink sink) {
        sink.emit("fetch", 3, (portfolioId == null ? "Generating" : "Resyncing") + " portfolio for " + username);
        SnapshotService.Result snap = snapshots.get(username, refresh, sink);

        sink.emit("rank", 72, "Scoring " + snap.data().repos().size() + " repositories");
        List<ScoredRepo> ranked = ranking.rank(snap.data().repos(), Instant.now());
        Map<String, Double> langs = ranking.topLanguages(snap.data().repos());
        List<ScoredRepo> featured = ranking.featured(ranked);
        sink.emit("rank", 78, "Selected " + featured.size() + " featured repositories");

        AiCopy copy = null;
        boolean needCopy = portfolioId == null || !snap.fromCache();
        if (needCopy) {
            sink.emit("ai", 82, "Writing portfolio copy");
            copy = ai.generate(snap.data(), featured, new ArrayList<>(langs.keySet()));
            sink.emit("ai", 92, copy.note());
        } else {
            sink.emit("ai", 92, "Snapshot unchanged, keeping existing copy");
        }

        sink.emit("save", 95, "Saving portfolio");
        SyncReport report = portfolios.applySnapshot(portfolioId, user.id(), templateKey, snap, ranked, langs, copy);
        sink.emit("save", 99, report.created() ? "Portfolio created" : "Resync applied, "
                + report.preservedEdits().size() + " manual edit(s) preserved");
        return new JobResult(report.portfolioId(), report);
    }
}
