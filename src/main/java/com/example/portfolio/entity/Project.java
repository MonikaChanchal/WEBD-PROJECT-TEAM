package com.example.portfolio.entity;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "projects")
public class Project {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "portfolio_id")
    private Portfolio portfolio;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProjectSource source = ProjectSource.GITHUB;

    @Column(length = 150)
    private String repoName;

    @Column(length = 200)
    private String title;

    @Column(length = 1000)
    private String description;

    @Column(length = 600)
    private String blurb;

    @Column(length = 500)
    private String url;

    @Column(length = 500)
    private String homepage;

    @Column(length = 60)
    private String language;

    private int stars;

    private int forks;

    private double score;

    @Column(length = 800)
    private String scoreBreakdown;

    /** comma separated */
    @Column(length = 300)
    private String topics = "";

    @Column(length = 1500)
    private String readmeExcerpt;

    private boolean hidden;

    /** true when the repo is in the current top six by score */
    private boolean featured;

    private int position;

    @Column(length = 300)
    private String editedFields = "";

    private Instant updatedAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Portfolio getPortfolio() { return portfolio; }
    public void setPortfolio(Portfolio portfolio) { this.portfolio = portfolio; }
    public ProjectSource getSource() { return source; }
    public void setSource(ProjectSource source) { this.source = source; }
    public String getRepoName() { return repoName; }
    public void setRepoName(String repoName) { this.repoName = repoName; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getBlurb() { return blurb; }
    public void setBlurb(String blurb) { this.blurb = blurb; }
    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }
    public String getHomepage() { return homepage; }
    public void setHomepage(String homepage) { this.homepage = homepage; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public int getStars() { return stars; }
    public void setStars(int stars) { this.stars = stars; }
    public int getForks() { return forks; }
    public void setForks(int forks) { this.forks = forks; }
    public double getScore() { return score; }
    public void setScore(double score) { this.score = score; }
    public String getScoreBreakdown() { return scoreBreakdown; }
    public void setScoreBreakdown(String scoreBreakdown) { this.scoreBreakdown = scoreBreakdown; }
    public String getTopics() { return topics; }
    public void setTopics(String topics) { this.topics = topics; }
    public String getReadmeExcerpt() { return readmeExcerpt; }
    public void setReadmeExcerpt(String readmeExcerpt) { this.readmeExcerpt = readmeExcerpt; }
    public boolean isHidden() { return hidden; }
    public void setHidden(boolean hidden) { this.hidden = hidden; }
    public boolean isFeatured() { return featured; }
    public void setFeatured(boolean featured) { this.featured = featured; }
    public int getPosition() { return position; }
    public void setPosition(int position) { this.position = position; }
    public String getEditedFields() { return editedFields; }
    public void setEditedFields(String editedFields) { this.editedFields = editedFields; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
