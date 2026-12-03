package com.example.portfolio.entity;

import jakarta.persistence.*;

import java.time.Instant;

/** Persisted copy of everything we fetched from GitHub for one username (JSON payload). */
@Entity
@Table(name = "github_snapshots")
public class GitHubSnapshot {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String githubUsername;

    @Lob
    @Column(nullable = false)
    private String payload;

    private int repoCount;

    @Column(nullable = false)
    private Instant fetchedAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getGithubUsername() { return githubUsername; }
    public void setGithubUsername(String githubUsername) { this.githubUsername = githubUsername; }
    public String getPayload() { return payload; }
    public void setPayload(String payload) { this.payload = payload; }
    public int getRepoCount() { return repoCount; }
    public void setRepoCount(int repoCount) { this.repoCount = repoCount; }
    public Instant getFetchedAt() { return fetchedAt; }
    public void setFetchedAt(Instant fetchedAt) { this.fetchedAt = fetchedAt; }
}
