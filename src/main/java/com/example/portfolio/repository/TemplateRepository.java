package com.example.portfolio.repository;

import com.example.portfolio.entity.Template;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TemplateRepository extends JpaRepository<Template, Long> {
    Optional<Template> findByTemplateKey(String templateKey);
    List<Template> findByEnabledTrueOrderBySortOrderAsc();
    List<Template> findAllByOrderBySortOrderAsc();
}
