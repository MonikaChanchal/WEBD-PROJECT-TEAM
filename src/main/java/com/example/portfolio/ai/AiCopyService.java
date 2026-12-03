package com.example.portfolio.ai;

import com.example.portfolio.github.RepoData;
import com.example.portfolio.github.SnapshotData;
import com.example.portfolio.ranking.ScoredRepo;
import com.example.portfolio.util.ReadmeUtil;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Generates portfolio copy with an LLM (Anthropic Messages API) when an API key is configured.
 * The output is validated by {@link CopyValidator}; any failure (no key, network, bad JSON, rule
 * violation) falls back to {@link FallbackCopyWriter}, so generation always completes offline.
 */
@Service
public class AiCopyService {
    private static final Logger log = LoggerFactory.getLogger(AiCopyService.class);

    private final boolean enabled;
    private final String apiKey;
    private final String model;
    private final RestClient http;
    private final ObjectMapper mapper;

    public AiCopyService(@Value("${app.ai.enabled:true}") boolean enabled,
                         @Value("${app.ai.api-key:}") String apiKey,
                         @Value("${app.ai.base-url:https://api.anthropic.com}") String baseUrl,
                         @Value("${app.ai.model:claude-sonnet-5-5}") String model,
                         @Value("${app.ai.timeout-seconds:30}") int timeoutSeconds,
                         ObjectMapper mapper) {
        this.enabled = enabled;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
        this.mapper = mapper;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(10_000);
        f.setReadTimeout(timeoutSeconds * 1000);
        this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(f).build();
    }

    public AiCopy generate(SnapshotData data, List<ScoredRepo> featured, List<String> topLanguages) {
        if (!enabled || apiKey.isBlank()) {
            return FallbackCopyWriter.write(data, featured, topLanguages,
                    enabled ? "No ANTHROPIC_API_KEY configured, used offline copy" : "AI disabled, used offline copy");
        }
        try {
            Set<String> names = new LinkedHashSet<>();
            featured.forEach(f -> names.add(f.repo().name()));
            String raw = callModel(prompt(data, featured, topLanguages));
            return CopyValidator.parseAndValidate(raw, names, mapper);
        } catch (Exception e) {
            log.warn("AI copy rejected, using fallback: {}", e.getMessage());
            return FallbackCopyWriter.write(data, featured, topLanguages,
                    "AI copy unavailable or invalid (" + shorten(e.getMessage()) + "), used offline copy");
        }
    }

    private String callModel(String userPrompt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("max_tokens", 1200);
        body.put("system", "You write concise, factual portfolio copy for software developers. "
                + "Use ONLY the facts provided. Never invent employers, awards, metrics or technologies. "
                + "Reply with a single JSON object and nothing else.");
        body.put("messages", List.of(Map.of("role", "user", "content", userPrompt)));

        JsonNode res = http.post()
                .uri("/v1/messages")
                .contentType(MediaType.APPLICATION_JSON)
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .body(body)
                .retrieve()
                .body(JsonNode.class);
        if (res == null) throw new IllegalStateException("empty AI response");
        StringBuilder sb = new StringBuilder();
        for (JsonNode part : res.path("content")) {
            if ("text".equals(part.path("type").asText())) sb.append(part.path("text").asText());
        }
        return sb.toString();
    }

    private String prompt(SnapshotData d, List<ScoredRepo> featured, List<String> langs) {
        StringBuilder p = new StringBuilder();
        p.append("Developer: ").append(d.name() == null ? d.username() : d.name()).append('\n');
        if (d.bio() != null) p.append("Bio: ").append(d.bio()).append('\n');
        p.append("Public repositories: ").append(d.publicRepos()).append(", followers: ").append(d.followers()).append('\n');
        p.append("Top languages: ").append(String.join(", ", langs)).append("\n\nFeatured repositories:\n");
        for (ScoredRepo s : featured) {
            RepoData r = s.repo();
            p.append("- repo: ").append(r.name()).append('\n');
            p.append("  description: ").append(r.description() == null ? "(none)" : r.description()).append('\n');
            p.append("  language: ").append(r.language() == null ? "(unknown)" : r.language())
                    .append(", stars: ").append(r.stars()).append('\n');
            if (r.topics() != null && !r.topics().isEmpty()) p.append("  topics: ").append(String.join(", ", r.topics())).append('\n');
            String ex = ReadmeUtil.excerpt(r.readme(), 400);
            if (!ex.isBlank()) p.append("  readme excerpt: ").append(ex).append('\n');
        }
        p.append("\nReturn JSON exactly in this shape:\n")
                .append("{\"headline\": \"5-100 chars, a professional one-line headline\", ")
                .append("\"summary\": \"40-600 chars, 2-3 sentences in third person\", ")
                .append("\"projects\": [{\"repo\": \"<exact repo name>\", \"blurb\": \"10-280 chars\"}]}\n")
                .append("Rules: include every featured repo exactly once using its exact name; plain text only; ")
                .append("no links, no markdown, no HTML; do not state facts that are not listed above.");
        return p.toString();
    }

    private static String shorten(String s) {
        if (s == null) return "error";
        return s.length() > 80 ? s.substring(0, 80) : s;
    }
}
