package com.example.portfolio.ranking;

import com.example.portfolio.github.RepoData;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RankingServiceTest {
    private final RankingService ranking = new RankingService();
    private final Instant now = Instant.now();

    private RepoData repo(String name, int stars, boolean fork, boolean archived, long daysAgo) {
        return new RepoData(name, "A useful project", "https://github.com/x/" + name, null, "Java", stars, 0,
                fork, archived, now.minus(daysAgo, ChronoUnit.DAYS), List.of("a", "b"), 100,
                Map.of("Java", 1000L), "readme ".repeat(300));
    }

    @Test
    void moreStarsAndRecentActivityRankHigher() {
        List<ScoredRepo> ranked = ranking.rank(List.of(repo("old", 1, false, false, 900), repo("hot", 150, false, false, 3)), now);
        assertEquals("hot", ranked.get(0).repo().name());
        assertTrue(ranked.get(0).score() > ranked.get(1).score());
    }

    @Test
    void scoreStaysWithinZeroAndHundred() {
        ScoredRepo s = ranking.score(repo("max", 100000, false, false, 0), now);
        assertTrue(s.score() <= 100.0 && s.score() > 0);
    }

    @Test
    void forksAndArchivedAreRankedAfterEligibleRepos() {
        List<ScoredRepo> ranked = ranking.rank(List.of(
                repo("forked", 5000, true, false, 1),
                repo("archived", 5000, false, true, 1),
                repo("normal", 1, false, false, 400)), now);
        assertEquals("normal", ranked.get(0).repo().name());
        assertFalse(ranked.get(1).eligible());
    }

    @Test
    void featuredReturnsAtMostSix() {
        List<RepoData> repos = new java.util.ArrayList<>();
        for (int i = 0; i < 10; i++) repos.add(repo("r" + i, i, false, false, i));
        assertEquals(6, ranking.featured(ranking.rank(repos, now)).size());
    }
}
