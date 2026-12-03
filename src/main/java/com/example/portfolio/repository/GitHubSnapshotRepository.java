package com.example.portfolio.repository;

import com.example.portfolio.entity.GitHubSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface GitHubSnapshotRepository extends JpaRepository<GitHubSnapshot, Long> {
    Optional<GitHubSnapshot> findByGithubUsername(String githubUsername);
}
