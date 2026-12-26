package com.arengineering.migrationcompanion.rules;

import java.util.List;

/**
 * Migration checklist derived from findings: an item is done when no
 * finding of its category remains. Honest by construction.
 */
public record Checklist(List<Item> items, int openFindings, int blockers) {

    public record Item(String category, String label, boolean done, long remaining) {
    }

    private static final List<String[]> STEPS = List.of(
            new String[]{RuleCatalog.JAVA, "Build on Java 17/21"},
            new String[]{RuleCatalog.JAKARTA, "javax -> jakarta namespace"},
            new String[]{RuleCatalog.SECURITY, "Spring Security 6 configuration"},
            new String[]{RuleCatalog.BOOT3, "Spring Boot 3 platform changes"},
            new String[]{RuleCatalog.PROPERTIES, "Renamed configuration properties"},
            new String[]{RuleCatalog.DEPENDENCIES, "Dependencies off end-of-life versions"},
            new String[]{RuleCatalog.TESTS, "Tests on JUnit 5 / modern Mockito"});

    public static Checklist from(List<Finding> findings) {
        List<Item> items = STEPS.stream().map(step -> {
            long remaining = findings.stream().filter(f -> f.category().equals(step[0])).count();
            return new Item(step[0], step[1], remaining == 0, remaining);
        }).toList();
        int blockers = (int) findings.stream().filter(f -> f.severity() == Finding.Severity.BLOCKER).count();
        return new Checklist(items, findings.size(), blockers);
    }

    public String nextStep() {
        return items.stream().filter(i -> !i.done()).findFirst()
                .map(i -> "Next: " + i.label() + " (" + i.remaining() + " finding(s) left).")
                .orElse("Checklist clear. Run the build and the test suite, then review behaviour changes Boot 3 does not flag for you.");
    }
}
