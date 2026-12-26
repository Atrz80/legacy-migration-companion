package com.arengineering.migrationcompanion.rules;

import java.util.regex.Pattern;

/**
 * A single line-based migration rule. Rules are deliberately dumb and
 * explainable: a regex, why it breaks, and what to do instead. No magic.
 */
public record MigrationRule(
        String id,
        String category,
        Finding.Severity severity,
        Pattern pattern,
        String explanation,
        String recommendedStep,
        String path) {

    public boolean matches(String line) {
        return pattern.matcher(line).find();
    }

    /** Default path: Spring Boot 2 -> 3. */
    static MigrationRule of(String id, String category, Finding.Severity sev, String regex,
                            String explanation, String step) {
        return ofPath("boot2->3", id, category, sev, regex, explanation, step);
    }

    static MigrationRule ofPath(String path, String id, String category, Finding.Severity sev, String regex,
                                String explanation, String step) {
        return new MigrationRule(id, category, sev, Pattern.compile(regex), explanation, step, path);
    }
}
