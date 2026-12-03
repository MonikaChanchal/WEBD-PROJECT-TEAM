package com.example.portfolio.ai;

import com.example.portfolio.github.RepoData;
import com.example.portfolio.github.SnapshotData;
import com.example.portfolio.ranking.ScoredRepo;
import com.example.portfolio.util.ReadmeUtil;
import com.example.portfolio.util.Texts;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Deterministic, offline copy generator. Used when AI is disabled, unreachable or fails validation. */
public final class FallbackCopyWriter {
    private FallbackCopyWriter() {}

    public static AiCopy write(SnapshotData d, List<ScoredRepo> featured, List<String> topLanguages, String note) {
        String who = Texts.blank(d.name()) ? d.username() : d.name();

        String headline;
        if (topLanguages.size() >= 2) {
            headline = topLanguages.get(0) + " and " + topLanguages.get(1) + " developer, " + d.publicRepos() + " public repositories";
        } else if (topLanguages.size() == 1) {
            headline = topLanguages.get(0) + " developer, " + d.publicRepos() + " public repositories";
        } else {
            headline = "Software developer on GitHub";
        }

        StringBuilder s = new StringBuilder();
        if (!Texts.blank(d.bio())) {
            s.append(d.bio().trim());
            if (!d.bio().trim().matches(".*[.!?]$")) s.append('.');
            s.append(' ');
        } else {
            s.append(who).append(" builds software");
            if (!topLanguages.isEmpty()) s.append(" mostly in ").append(String.join(", ", topLanguages.subList(0, Math.min(3, topLanguages.size()))));
            s.append(". ");
        }
        List<String> names = new ArrayList<>();
        for (ScoredRepo r : featured) {
            if (names.size() < 3) names.add(r.repo().name());
        }
        if (!names.isEmpty()) s.append("Selected work includes ").append(join(names)).append(". ");
        s.append(d.followers()).append(d.followers() == 1 ? " follower" : " followers").append(" on GitHub.");

        Map<String, String> blurbs = new LinkedHashMap<>();
        for (ScoredRepo sr : featured) {
            RepoData r = sr.repo();
            String base = !Texts.blank(r.description()) ? r.description().trim()
                    : ReadmeUtil.excerpt(r.readme(), 160);
            if (Texts.blank(base)) base = "A " + (r.language() == null ? "software" : r.language()) + " project";
            if (!base.matches(".*[.!?\u2026]$")) base += ".";
            StringBuilder b = new StringBuilder(base);
            if (r.language() != null) b.append(" Written in ").append(r.language()).append('.');
            if (r.stars() > 0) b.append(' ').append(r.stars()).append(r.stars() == 1 ? " star." : " stars.");
            blurbs.put(r.name(), Texts.cut(b.toString().replaceAll("[<>]", ""), CopyValidator.BLURB_MAX));
        }
        return new AiCopy(Texts.cut(headline, CopyValidator.HEADLINE_MAX),
                Texts.cut(s.toString().replaceAll("[<>]", ""), CopyValidator.SUMMARY_MAX),
                blurbs, "FALLBACK", note);
    }

    private static String join(List<String> names) {
        if (names.size() == 1) return names.get(0);
        return String.join(", ", names.subList(0, names.size() - 1)) + " and " + names.get(names.size() - 1);
    }
}
