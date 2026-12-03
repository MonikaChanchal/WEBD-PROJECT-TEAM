package com.example.portfolio.util;

public final class Texts {
    private Texts() {}

    public static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    public static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    public static String cut(String s, int max) {
        if (s == null) return null;
        if (s.length() <= max) return s;
        return s.substring(0, Math.max(0, max - 1)).trim() + "\u2026";
    }

    /** Only http(s) links are accepted so we never render javascript: URLs. */
    public static boolean isHttpUrl(String s) {
        if (blank(s)) return true;
        String l = s.trim().toLowerCase();
        return (l.startsWith("http://") || l.startsWith("https://")) && !l.contains(" ");
    }

    public static String slugify(String s) {
        if (s == null) return "";
        String x = s.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        return x;
    }
}
