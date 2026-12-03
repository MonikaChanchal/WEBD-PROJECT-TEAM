package com.example.portfolio.ranking;

import com.example.portfolio.github.RepoData;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Featured repository score (0-100). Documented in README.md as well.
 *
 *   stars          30  min(1, ln(1+stars)/ln(1+200))
 *   recency        20  exp(-daysSinceLastPush/365)
 *   documentation  15  description 5 + README (>=1500 chars 10, >=300 chars 6, any 3)
 *   forks          10  min(1, ln(1+forks)/ln(1+50))
 *   originality    10  10 for a repo the user created, 0 for a fork
 *   completeness   10  topics (2 each, max 3) + homepage 4
 *   breadth         5  languages used (1 to 3 counted)
 *
 * Forks and archived repos are ineligible for the featured six unless there are not enough other repos.
 */
@Service
public class RankingService {
    public static final int FEATURED_COUNT = 6;

    public List<ScoredRepo> rank(List<RepoData> repos, Instant now) {
        List<ScoredRepo> out = new ArrayList<>();
        for (RepoData r : repos) out.add(score(r, now));
        out.sort(Comparator
                .comparing(ScoredRepo::eligible).reversed()
                .thenComparing(Comparator.comparingDouble(ScoredRepo::score).reversed())
                .thenComparing(s -> s.repo().name()));
        return out;
    }

    public List<ScoredRepo> featured(List<ScoredRepo> ranked) {
        return new ArrayList<>(ranked.subList(0, Math.min(FEATURED_COUNT, ranked.size())));
    }

    public ScoredRepo score(RepoData r, Instant now) {
        Map<String, Double> b = new LinkedHashMap<>();
        b.put("stars", round(30 * Math.min(1.0, Math.log1p(r.stars()) / Math.log1p(200))));
        b.put("recency", round(20 * recency(r.pushedAt(), now)));
        b.put("documentation", round(documentation(r)));
        b.put("forks", round(10 * Math.min(1.0, Math.log1p(r.forks()) / Math.log1p(50))));
        b.put("originality", r.fork() ? 0.0 : 10.0);
        int topics = r.topics() == null ? 0 : Math.min(3, r.topics().size());
        boolean hasHome = r.homepage() != null && !r.homepage().isBlank();
        b.put("completeness", round(topics * 2.0 + (hasHome ? 4 : 0)));
        int langs = r.languages() != null && !r.languages().isEmpty()
                ? Math.min(3, r.languages().size())
                : (r.language() != null ? 1 : 0);
        b.put("breadth", round(5.0 * langs / 3.0));
        double total = round(b.values().stream().mapToDouble(Double::doubleValue).sum());
        boolean eligible = !r.fork() && !r.archived();
        return new ScoredRepo(r, total, b, eligible);
    }

    private double recency(Instant pushed, Instant now) {
        if (pushed == null) return 0;
        double days = Math.max(0, Duration.between(pushed, now).toDays());
        return Math.exp(-days / 365.0);
    }

    private double documentation(RepoData r) {
        double d = (r.description() != null && !r.description().isBlank()) ? 5 : 0;
        int len = r.readme() == null ? 0 : r.readme().length();
        if (len >= 1500) d += 10;
        else if (len >= 300) d += 6;
        else if (len > 0) d += 3;
        return d;
    }

    /** Language share (percent) over the user's own repos that have language data, top five. */
    public LinkedHashMap<String, Double> topLanguages(List<RepoData> repos) {
        Map<String, Double> bytes = new HashMap<>();
        for (RepoData r : repos) {
            if (r.fork()) continue;
            if (r.languages() != null && !r.languages().isEmpty()) {
                r.languages().forEach((k, v) -> bytes.merge(k, v.doubleValue(), Double::sum));
            } else if (r.language() != null) {
                bytes.merge(r.language(), Math.max(1.0, r.sizeKb()) * 1024, Double::sum);
            }
        }
        double total = bytes.values().stream().mapToDouble(Double::doubleValue).sum();
        LinkedHashMap<String, Double> out = new LinkedHashMap<>();
        if (total <= 0) return out;
        bytes.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .limit(5)
                .forEach(e -> out.put(e.getKey(), Math.round(e.getValue() / total * 1000.0) / 10.0));
        return out;
    }

    private static double round(double v) {
        return Math.round(v * 10.0) / 10.0;
    }
}
