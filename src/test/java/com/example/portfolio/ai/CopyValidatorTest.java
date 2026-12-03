package com.example.portfolio.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class CopyValidatorTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final Set<String> repos = Set.of("alpha");

    private String json(String headline, String summary, String repo, String blurb) {
        return "{\"headline\":\"" + headline + "\",\"summary\":\"" + summary
                + "\",\"projects\":[{\"repo\":\"" + repo + "\",\"blurb\":\"" + blurb + "\"}]}";
    }

    private static final String SUMMARY = "A backend developer who builds small, well documented tools in Java.";

    @Test
    void acceptsValidCopyEvenInsideCodeFences() {
        String raw = "```json\n" + json("Java backend developer", SUMMARY, "alpha", "A command line tool for parsing logs.") + "\n```";
        AiCopy c = CopyValidator.parseAndValidate(raw, repos, mapper);
        assertEquals("AI", c.source());
        assertEquals("A command line tool for parsing logs.", c.blurbs().get("alpha"));
    }

    @Test
    void rejectsUnknownRepository() {
        assertThrows(IllegalArgumentException.class, () ->
                CopyValidator.parseAndValidate(json("Java backend developer", SUMMARY, "beta", "A command line tool."), repos, mapper));
    }

    @Test
    void rejectsLinksAndMarkup() {
        assertThrows(IllegalArgumentException.class, () ->
                CopyValidator.parseAndValidate(json("Java backend developer", SUMMARY, "alpha", "See https://example.com for more."), repos, mapper));
    }

    @Test
    void rejectsTooShortSummaryAndInvalidJson() {
        assertThrows(IllegalArgumentException.class, () ->
                CopyValidator.parseAndValidate(json("Java backend developer", "Too short", "alpha", "A command line tool."), repos, mapper));
        assertThrows(IllegalArgumentException.class, () -> CopyValidator.parseAndValidate("not json at all", repos, mapper));
    }
}
