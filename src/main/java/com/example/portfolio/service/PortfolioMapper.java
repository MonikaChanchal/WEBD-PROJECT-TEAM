package com.example.portfolio.service;

import com.example.portfolio.dto.Dtos.*;
import com.example.portfolio.entity.Portfolio;
import com.example.portfolio.entity.Project;
import com.example.portfolio.util.EditSet;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class PortfolioMapper {
    private final ObjectMapper mapper;

    public PortfolioMapper(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    /** editor = true keeps hidden projects and edit metadata; false builds the public view. */
    public PortfolioDto toDto(Portfolio p, boolean editor) {
        List<ProjectDto> projects = new ArrayList<>();
        for (Project pr : p.getProjects()) {
            if (!editor && pr.isHidden()) continue;
            projects.add(toDto(pr, editor));
        }
        return new PortfolioDto(p.getId(), editor ? p.getGithubUsername() : null, p.getSlug(), p.getDisplayName(),
                p.getHeadline(), p.getSummary(), p.getLocation(), p.getAvatarUrl(), p.getGithubUrl(),
                p.getWebsiteUrl(), p.getTemplateKey(), p.isPublished(), editor ? p.getAiSource() : null,
                languages(p.getTopLanguages()), projects,
                editor ? EditSet.parse(p.getEditedFields()).list() : List.of(),
                editor ? p.getLastSyncedAt() : null, editor ? p.getSnapshotFetchedAt() : null,
                p.getUpdatedAt(), p.getViewCount());
    }

    public ProjectDto toDto(Project pr, boolean editor) {
        return new ProjectDto(pr.getId(), pr.getSource().name(), pr.getRepoName(), pr.getTitle(),
                pr.getDescription(), pr.getBlurb(), pr.getUrl(), pr.getHomepage(), pr.getLanguage(),
                pr.getStars(), pr.getForks(), pr.getScore(), breakdown(pr.getScoreBreakdown()),
                csv(pr.getTopics()), pr.isHidden(), pr.isFeatured(), pr.getPosition(),
                editor ? EditSet.parse(pr.getEditedFields()).list() : List.of());
    }

    public PortfolioSummaryDto toSummary(Portfolio p) {
        return new PortfolioSummaryDto(p.getId(), p.getSlug(), p.getDisplayName(), p.getGithubUsername(),
                p.getAvatarUrl(), p.getHeadline(), p.getTemplateKey(), p.isPublished(), p.getUpdatedAt(),
                p.getViewCount(), languages(p.getTopLanguages()), p.getOwner().getUsername());
    }

    public List<LangShare> languages(String s) {
        List<LangShare> out = new ArrayList<>();
        if (s == null || s.isBlank()) return out;
        for (String part : s.split(",")) {
            int i = part.lastIndexOf(':');
            if (i < 1) continue;
            try {
                out.add(new LangShare(part.substring(0, i), Double.parseDouble(part.substring(i + 1))));
            } catch (NumberFormatException ignored) {
                // skip malformed entry
            }
        }
        return out;
    }

    public List<String> csv(String s) {
        if (s == null || s.isBlank()) return new ArrayList<>();
        List<String> out = new ArrayList<>();
        Arrays.stream(s.split(",")).map(String::trim).filter(x -> !x.isEmpty()).forEach(out::add);
        return out;
    }

    public Map<String, Double> breakdown(String json) {
        if (json == null || json.isBlank()) return new LinkedHashMap<>();
        try {
            return mapper.readValue(json, new TypeReference<LinkedHashMap<String, Double>>() {});
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    public String breakdownJson(Map<String, Double> b) {
        try {
            return mapper.writeValueAsString(b);
        } catch (Exception e) {
            return "{}";
        }
    }
}
