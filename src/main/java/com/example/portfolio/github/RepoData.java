package com.example.portfolio.github;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record RepoData(
        String name,
        String description,
        String htmlUrl,
        String homepage,
        String language,
        int stars,
        int forks,
        boolean fork,
        boolean archived,
        Instant pushedAt,
        List<String> topics,
        long sizeKb,
        Map<String, Long> languages,
        String readme) {

    public RepoData withDetails(Map<String, Long> langs, String readmeText) {
        return new RepoData(name, description, htmlUrl, homepage, language, stars, forks, fork, archived,
                pushedAt, topics, sizeKb, langs, readmeText);
    }
}
