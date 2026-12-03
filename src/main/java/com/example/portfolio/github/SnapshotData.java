package com.example.portfolio.github;

import java.time.Instant;
import java.util.List;

/** Everything we know about a GitHub user at one point in time. This is what gets cached. */
public record SnapshotData(
        String username,
        String name,
        String bio,
        String avatarUrl,
        String htmlUrl,
        String location,
        String blog,
        String company,
        int publicRepos,
        int followers,
        List<RepoData> repos,
        Instant fetchedAt) {
}
