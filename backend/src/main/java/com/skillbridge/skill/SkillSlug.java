package com.skillbridge.skill;

import java.util.Locale;
import java.util.Map;

/** Normalizes free-text skill names so that "ReactJS", "react" and " React " are the same tag. */
public final class SkillSlug {
    private static final Map<String, String> ALIASES = Map.ofEntries(
            Map.entry("js", "javascript"),
            Map.entry("ts", "typescript"),
            Map.entry("reactjs", "react"),
            Map.entry("react-js", "react"),
            Map.entry("nodejs", "node-js"),
            Map.entry("node", "node-js"),
            Map.entry("golang", "go"),
            Map.entry("k8s", "kubernetes"),
            Map.entry("postgres", "postgresql"),
            Map.entry("ui-ux", "ui-ux-design"),
            Map.entry("ux-ui", "ui-ux-design"),
            Map.entry("ux-ui-design", "ui-ux-design"),
            Map.entry("data-structures-and-algorithms", "dsa"),
            Map.entry("data-structures-algorithms", "dsa"));

    private SkillSlug() {}

    /** Returns an empty string when the name contains no letters or digits. */
    public static String of(String name) {
        String slug = name.strip().toLowerCase(Locale.ROOT)
                // Keep C, C++, C# and .NET distinct.
                .replace("+", "plus")
                .replace("#", "sharp")
                .replaceAll("^\\.", "dot")
                .replaceAll("[^\\p{L}\\p{N}]+", "-")
                .replaceAll("^-+|-+$", "");
        return ALIASES.getOrDefault(slug, slug);
    }
}
