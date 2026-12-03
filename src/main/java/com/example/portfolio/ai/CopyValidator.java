package com.example.portfolio.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Validates model output before it is allowed anywhere near a portfolio.
 * Any violation throws IllegalArgumentException, which makes the caller use the offline fallback.
 */
public final class CopyValidator {
    static final int HEADLINE_MIN = 5, HEADLINE_MAX = 100;
    static final int SUMMARY_MIN = 40, SUMMARY_MAX = 600;
    static final int BLURB_MIN = 10, BLURB_MAX = 280;
    private static final Pattern MARKUP = Pattern.compile("[<>]|https?://|www\\.|```|\\[[^\\]]*\\]\\(");
    private static final Pattern PLACEHOLDER = Pattern.compile("(?i)lorem ipsum|\\[[a-z ]+\\]|\\{\\{|as an ai");

    private CopyValidator() {}

    public static AiCopy parseAndValidate(String raw, Set<String> repoNames, ObjectMapper mapper) {
        if (raw == null || raw.isBlank()) throw new IllegalArgumentException("empty response");
        int a = raw.indexOf('{');
        int b = raw.lastIndexOf('}');
        if (a < 0 || b <= a) throw new IllegalArgumentException("no JSON object in response");
        JsonNode root;
        try {
            root = mapper.readTree(raw.substring(a, b + 1));
        } catch (Exception e) {
            throw new IllegalArgumentException("response is not valid JSON");
        }

        String headline = text(root, "headline");
        String summary = text(root, "summary");
        check("headline", headline, HEADLINE_MIN, HEADLINE_MAX);
        check("summary", summary, SUMMARY_MIN, SUMMARY_MAX);

        JsonNode projects = root.path("projects");
        if (!projects.isArray()) throw new IllegalArgumentException("projects must be an array");
        Map<String, String> blurbs = new LinkedHashMap<>();
        for (JsonNode p : projects) {
            String repo = text(p, "repo");
            String blurb = text(p, "blurb");
            if (!repoNames.contains(repo)) throw new IllegalArgumentException("unknown repository '" + repo + "'");
            check("blurb for " + repo, blurb, BLURB_MIN, BLURB_MAX);
            blurbs.put(repo, blurb);
        }
        for (String name : repoNames) {
            if (!blurbs.containsKey(name)) throw new IllegalArgumentException("missing blurb for " + name);
        }
        return new AiCopy(headline, summary, blurbs, "AI", "AI copy validated");
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n.path(field);
        return v.isTextual() ? v.asText().trim() : "";
    }

    private static void check(String what, String value, int min, int max) {
        if (value.length() < min || value.length() > max) {
            throw new IllegalArgumentException(what + " length " + value.length() + " outside " + min + "-" + max);
        }
        if (MARKUP.matcher(value).find()) throw new IllegalArgumentException(what + " contains markup or links");
        if (PLACEHOLDER.matcher(value).find()) throw new IllegalArgumentException(what + " contains placeholder text");
    }

    public static List<String> limits() {
        return List.of("headline " + HEADLINE_MIN + "-" + HEADLINE_MAX, "summary " + SUMMARY_MIN + "-" + SUMMARY_MAX,
                "blurb " + BLURB_MIN + "-" + BLURB_MAX);
    }
}
