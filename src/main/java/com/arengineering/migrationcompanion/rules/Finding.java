package com.arengineering.migrationcompanion.rules;

/** One migration problem spotted in the watched project. */
public record Finding(
        String ruleId,
        String category,
        Severity severity,
        String file,
        int line,
        String snippet,
        String explanation,
        String recommendedStep,
        String suggestedCode) {

    public enum Severity { BLOCKER, WARNING, INFO }

    /** Stable identity used to detect resolved / new findings between scans. */
    public String key() {
        return ruleId + "|" + file + "|" + snippet.trim();
    }
}
