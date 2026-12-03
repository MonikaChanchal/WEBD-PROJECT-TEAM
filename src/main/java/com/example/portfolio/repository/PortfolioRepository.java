package com.example.portfolio.repository;

import com.example.portfolio.entity.Portfolio;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PortfolioRepository extends JpaRepository<Portfolio, Long> {
    Optional<Portfolio> findBySlug(String slug);
    boolean existsBySlug(String slug);
    boolean existsBySlugAndIdNot(String slug, Long id);
    List<Portfolio> findByOwnerIdOrderByUpdatedAtDesc(Long ownerId);
    List<Portfolio> findByPublishedTrueOrderByPublishedAtDesc();
    List<Portfolio> findAllByOrderByUpdatedAtDesc();
    Optional<Portfolio> findByOwnerIdAndGithubUsernameIgnoreCase(Long ownerId, String githubUsername);
    long countByPublishedTrue();
    long countByOwnerId(Long ownerId);
}
