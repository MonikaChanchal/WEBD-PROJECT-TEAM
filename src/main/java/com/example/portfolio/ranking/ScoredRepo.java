package com.example.portfolio.ranking;

import com.example.portfolio.github.RepoData;

import java.util.Map;

public record ScoredRepo(RepoData repo, double score, Map<String, Double> breakdown, boolean eligible) {
}
