package com.example.portfolio.github;

import com.example.portfolio.exception.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

/** Thin wrapper around the GitHub REST API. */
@Component
public class GitHubClient {
    private static final int PER_PAGE = 100;
    private static final int README_LIMIT = 8000;

    private final RestClient http;
    private final int maxPages;

    public GitHubClient(@Value("${app.github.token:}") String token,
                        @Value("${app.github.base-url:https://api.github.com}") String baseUrl,
                        @Value("${app.github.max-pages:5}") int maxPages,
                        @Value("${app.github.timeout-seconds:15}") int timeoutSeconds) {
        this.maxPages = maxPages;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(timeoutSeconds * 1000);
        f.setReadTimeout(timeoutSeconds * 1000);
        RestClient.Builder b = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(f)
                .defaultHeader("User-Agent", "github-portfolio-generator")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28");
        if (token != null && !token.isBlank()) {
            b.defaultHeader("Authorization", "Bearer " + token.trim());
        }
        this.http = b.build();
    }

    public JsonNode user(String username) {
        return getJson("/users/{u}", username);
    }

    /** Public, non-fork-filtered repos of the user, following pagination. */
    public List<RepoData> repos(String username, IntConsumer onPage) {
        List<RepoData> out = new ArrayList<>();
        for (int page = 1; page <= maxPages; page++) {
            onPage.accept(page);
            JsonNode arr = getJson("/users/{u}/repos?type=owner&sort=pushed&per_page=" + PER_PAGE + "&page={p}",
                    username, page);
            if (arr == null || !arr.isArray()) break;
            for (JsonNode n : arr) out.add(parseRepo(n));
            if (arr.size() < PER_PAGE) break;
        }
        return out;
    }

    public Map<String, Long> languages(String owner, String repo) {
        Map<String, Long> m = new LinkedHashMap<>();
        try {
            JsonNode n = getJson("/repos/{o}/{r}/languages", owner, repo);
            if (n != null) n.fields().forEachRemaining(e -> m.put(e.getKey(), e.getValue().asLong()));
        } catch (ApiException e) {
            if (e.getStatus() == HttpStatus.TOO_MANY_REQUESTS) throw e;
        }
        return m;
    }

    /** README as plain markdown text, or null when the repo has none. */
    public String readme(String owner, String repo) {
        try {
            String text = http.get()
                    .uri("/repos/{o}/{r}/readme", owner, repo)
                    .header("Accept", "application/vnd.github.raw+json")
                    .retrieve()
                    .body(String.class);
            if (text == null) return null;
            return text.length() > README_LIMIT ? text.substring(0, README_LIMIT) : text;
        } catch (HttpClientErrorException e) {
            if (isRateLimit(e)) throw rateLimit();
            return null;
        } catch (HttpServerErrorException | ResourceAccessException e) {
            return null;
        }
    }

    private JsonNode getJson(String uri, Object... vars) {
        try {
            return http.get().uri(uri, vars)
                    .header("Accept", "application/vnd.github+json")
                    .retrieve()
                    .body(JsonNode.class);
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().value() == 404) {
                throw ApiException.notFound("GitHub user or repository not found");
            }
            if (isRateLimit(e)) throw rateLimit();
            throw new ApiException(HttpStatus.BAD_GATEWAY, "GitHub returned " + e.getStatusCode().value());
        } catch (HttpServerErrorException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "GitHub is having problems (" + e.getStatusCode().value() + ")");
        } catch (ResourceAccessException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Cannot reach GitHub: " + e.getMessage());
        }
    }

    private static boolean isRateLimit(HttpClientErrorException e) {
        int s = e.getStatusCode().value();
        if (s == 429) return true;
        if (s != 403) return false;
        String remaining = e.getResponseHeaders() == null ? null : e.getResponseHeaders().getFirst("X-RateLimit-Remaining");
        return "0".equals(remaining) || e.getResponseBodyAsString().toLowerCase().contains("rate limit");
    }

    private static ApiException rateLimit() {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS,
                "GitHub rate limit reached. Set the GITHUB_TOKEN environment variable or try again later.");
    }

    private static RepoData parseRepo(JsonNode n) {
        List<String> topics = new ArrayList<>();
        n.path("topics").forEach(t -> topics.add(t.asText()));
        return new RepoData(
                n.path("name").asText(),
                textOrNull(n, "description"),
                n.path("html_url").asText(),
                textOrNull(n, "homepage"),
                textOrNull(n, "language"),
                n.path("stargazers_count").asInt(),
                n.path("forks_count").asInt(),
                n.path("fork").asBoolean(),
                n.path("archived").asBoolean(),
                instant(n, "pushed_at"),
                topics,
                n.path("size").asLong(),
                null,
                null);
    }

    public static String textOrNull(JsonNode n, String field) {
        JsonNode v = n.path(field);
        if (v.isMissingNode() || v.isNull()) return null;
        String s = v.asText();
        return s.isBlank() ? null : s;
    }

    public static Instant instant(JsonNode n, String field) {
        String s = textOrNull(n, field);
        try {
            return s == null ? null : Instant.parse(s);
        } catch (Exception e) {
            return null;
        }
    }
}
