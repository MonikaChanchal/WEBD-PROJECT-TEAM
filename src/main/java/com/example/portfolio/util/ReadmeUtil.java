package com.example.portfolio.util;

import java.util.regex.Pattern;

/** Turns README markdown into a short plain-text excerpt. */
public final class ReadmeUtil {
    private static final Pattern FENCE = Pattern.compile("(?s)```.*?```|~~~.*?~~~");
    private static final Pattern COMMENT = Pattern.compile("(?s)<!--.*?-->");
    private static final Pattern HTML = Pattern.compile("<[^>]+>");
    private static final Pattern IMAGE = Pattern.compile("!\\[[^\\]]*\\]\\([^)]*\\)");
    private static final Pattern BADGE_LINK = Pattern.compile("\\[!\\[[^\\]]*\\]\\([^)]*\\)\\]\\([^)]*\\)");
    private static final Pattern LINK = Pattern.compile("\\[([^\\]]+)\\]\\([^)]*\\)");
    private static final Pattern BARE_URL = Pattern.compile("https?://\\S+");

    private ReadmeUtil() {}

    public static String excerpt(String markdown, int max) {
        if (markdown == null || markdown.isBlank()) return "";
        String s = FENCE.matcher(markdown).replaceAll(" ");
        s = COMMENT.matcher(s).replaceAll(" ");
        s = BADGE_LINK.matcher(s).replaceAll(" ");
        s = IMAGE.matcher(s).replaceAll(" ");
        s = LINK.matcher(s).replaceAll("$1");
        s = HTML.matcher(s).replaceAll(" ");
        s = BARE_URL.matcher(s).replaceAll(" ");

        StringBuilder sb = new StringBuilder();
        for (String raw : s.split("\\R")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("#")) continue;                 // headings
            if (line.startsWith("|") || line.startsWith("---") || line.startsWith("===")) continue;
            line = line.replaceAll("^[>\\-*+]\\s+", "").replaceAll("[*_`]", "").trim();
            if (line.length() < 15) continue;
            sb.append(line).append(' ');
            if (sb.length() >= max) break;
        }
        String out = sb.toString().replaceAll("\\s+", " ").trim();
        if (out.length() <= max) return out;
        String cut = out.substring(0, max);
        int dot = Math.max(cut.lastIndexOf(". "), cut.lastIndexOf("! "));
        if (dot > max / 2) return cut.substring(0, dot + 1);
        int sp = cut.lastIndexOf(' ');
        return (sp > 0 ? cut.substring(0, sp) : cut).trim() + "\u2026";
    }
}
