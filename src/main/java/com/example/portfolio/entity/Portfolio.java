package com.example.portfolio.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "portfolios")
public class Portfolio {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id")
    private User owner;

    @Column(nullable = false, length = 100)
    private String githubUsername;

    @Column(nullable = false, unique = true, length = 40)
    private String slug;

    @Column(length = 120)
    private String displayName;

    @Column(length = 200)
    private String headline;

    @Column(length = 2000)
    private String summary;

    @Column(length = 120)
    private String location;

    @Column(length = 500)
    private String avatarUrl;

    @Column(length = 300)
    private String githubUrl;

    @Column(length = 300)
    private String websiteUrl;

    @Column(nullable = false, length = 40)
    private String templateKey = "aurora";

    private boolean published;

    private Instant publishedAt;

    /** Comma separated names of fields the creator edited by hand; resync never overwrites these. */
    @Column(length = 1000)
    private String editedFields = "";

    /** AI or FALLBACK: where the generated copy came from. */
    @Column(length = 20)
    private String aiSource;

    /** "Java:52.3,Python:30.1" */
    @Column(length = 500)
    private String topLanguages = "";

    private Instant lastSyncedAt;

    private Instant snapshotFetchedAt;

    private long viewCount;

    private Instant createdAt = Instant.now();

    private Instant updatedAt = Instant.now();

    @OneToMany(mappedBy = "portfolio", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position ASC, id ASC")
    private List<Project> projects = new ArrayList<>();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public User getOwner() { return owner; }
    public void setOwner(User owner) { this.owner = owner; }
    public String getGithubUsername() { return githubUsername; }
    public void setGithubUsername(String githubUsername) { this.githubUsername = githubUsername; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getHeadline() { return headline; }
    public void setHeadline(String headline) { this.headline = headline; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }
    public String getGithubUrl() { return githubUrl; }
    public void setGithubUrl(String githubUrl) { this.githubUrl = githubUrl; }
    public String getWebsiteUrl() { return websiteUrl; }
    public void setWebsiteUrl(String websiteUrl) { this.websiteUrl = websiteUrl; }
    public String getTemplateKey() { return templateKey; }
    public void setTemplateKey(String templateKey) { this.templateKey = templateKey; }
    public boolean isPublished() { return published; }
    public void setPublished(boolean published) { this.published = published; }
    public Instant getPublishedAt() { return publishedAt; }
    public void setPublishedAt(Instant publishedAt) { this.publishedAt = publishedAt; }
    public String getEditedFields() { return editedFields; }
    public void setEditedFields(String editedFields) { this.editedFields = editedFields; }
    public String getAiSource() { return aiSource; }
    public void setAiSource(String aiSource) { this.aiSource = aiSource; }
    public String getTopLanguages() { return topLanguages; }
    public void setTopLanguages(String topLanguages) { this.topLanguages = topLanguages; }
    public Instant getLastSyncedAt() { return lastSyncedAt; }
    public void setLastSyncedAt(Instant lastSyncedAt) { this.lastSyncedAt = lastSyncedAt; }
    public Instant getSnapshotFetchedAt() { return snapshotFetchedAt; }
    public void setSnapshotFetchedAt(Instant snapshotFetchedAt) { this.snapshotFetchedAt = snapshotFetchedAt; }
    public long getViewCount() { return viewCount; }
    public void setViewCount(long viewCount) { this.viewCount = viewCount; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public List<Project> getProjects() { return projects; }
    public void setProjects(List<Project> projects) { this.projects = projects; }
}
