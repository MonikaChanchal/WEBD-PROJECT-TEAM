package com.example.portfolio.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** All request/response shapes of the REST API in one place. */
public final class Dtos {
    private Dtos() {}

    public record LangShare(String name, double percent) {}

    public record ProjectDto(Long id, String source, String repoName, String title, String description,
                             String blurb, String url, String homepage, String language, int stars, int forks,
                             double score, Map<String, Double> breakdown, List<String> topics,
                             boolean hidden, boolean featured, int position, List<String> editedFields) {}

    /** Used for both the editor (all fields, hidden projects included) and the public page. */
    public record PortfolioDto(Long id, String githubUsername, String slug, String displayName, String headline,
                               String summary, String location, String avatarUrl, String githubUrl,
                               String websiteUrl, String templateKey, boolean published, String aiSource,
                               List<LangShare> languages, List<ProjectDto> projects, List<String> editedFields,
                               Instant lastSyncedAt, Instant snapshotFetchedAt, Instant updatedAt, long viewCount) {}

    public record PortfolioSummaryDto(Long id, String slug, String displayName, String githubUsername,
                                      String avatarUrl, String headline, String templateKey, boolean published,
                                      Instant updatedAt, long viewCount, List<LangShare> languages,
                                      String ownerUsername) {}

    public record TemplateDto(String key, String name, String description, String accent, boolean enabled) {}

    public record SyncReport(Long portfolioId, boolean created, boolean fromCache, String snapshotSource,
                             String aiSource, String aiNote, int refreshedFields, List<String> preservedEdits,
                             int projectsAdded, int projectsUpdated) {}

    public record UserDto(Long id, String username, String email, String role, boolean enabled,
                          Instant createdAt, long portfolios) {}

    public record GenerateRequest(String githubUsername, String templateKey) {}

    public record ResyncRequest(Boolean refresh) {}

    public record OrderRequest(List<Long> ids) {}

    public record RegisterRequest(String username, String email, String password) {}

    public record LoginRequest(String username, String password) {}
}
