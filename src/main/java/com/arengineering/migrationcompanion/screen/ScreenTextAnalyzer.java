package com.arengineering.migrationcompanion.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure analysis of text seen on screen (from OCR or a vision model).
 * Detects the things a pair-programmer would spot over your shoulder:
 * compilation errors, stack traces, failing tests, Boot startup failures.
 * Kept free of AWT/OCR so it is fully unit-testable with simulated OCR text.
 */
public final class ScreenTextAnalyzer {

    public record Advice(String kind, String message) {
    }

    private static final Pattern COMPILATION_ERROR = Pattern.compile(
            "(?i)(cannot find symbol|package javax\\.[\\w.]+ does not exist|class .* is public.*should be declared|incompatible types|method .* cannot be applied)");
    private static final Pattern JAVAX_PACKAGE = Pattern.compile("package (javax\\.[\\w.]+) does not exist");
    private static final Pattern STACK_TRACE = Pattern.compile(
            "(?m)^\\s*at [\\w.$]+\\([\\w.$]+\\.java:\\d+\\)");
    private static final Pattern EXCEPTION = Pattern.compile(
            "\\b([\\w.]+(?:Exception|Error))(?::\\s*(.+))?");
    private static final Pattern TESTS_FAILED = Pattern.compile(
            "(?i)Tests run: (\\d+), Failures: (\\d+), Errors: (\\d+)");
    private static final Pattern BUILD_RESULT = Pattern.compile("(?i)BUILD (SUCCESS|FAILURE)");
    private static final Pattern PORT_IN_USE = Pattern.compile("(?i)Port (\\d+) was already in use|Address already in use");
    private static final Pattern BEAN_ERROR = Pattern.compile(
            "(?i)(No qualifying bean|UnsatisfiedDependencyException|BeanCreationException|APPLICATION FAILED TO START)");

    private ScreenTextAnalyzer() {
    }

    public static List<Advice> analyze(String screenText) {
        List<Advice> advice = new ArrayList<>();
        if (screenText == null || screenText.isBlank()) return advice;

        Matcher javax = JAVAX_PACKAGE.matcher(screenText);
        if (javax.find()) {
            String pkg = javax.group(1);
            String jakarta = pkg.replace("javax.", "jakarta.");
            advice.add(new Advice("compilation",
                    "I see it: package " + pkg + " does not exist. That javax should already be jakarta — "
                            + "paste this import and check the other javax imports in that file:\n"
                            + "```java\nimport " + jakarta + ".*;\n```\n"
                            + "Then compile again:\n```bash\nmvn -q compile\n```"));
        } else if (COMPILATION_ERROR.matcher(screenText).find()) {
            advice.add(new Advice("compilation",
                    "I can see a compilation error on your screen. During a Boot 3 migration the usual suspects are "
                            + "javax imports, WebSecurityConfigurerAdapter and removed Security DSL methods - "
                            + "check the findings list, the exact line is probably already flagged there."));
        }

        Matcher tests = TESTS_FAILED.matcher(screenText);
        if (tests.find() && (!tests.group(2).equals("0") || !tests.group(3).equals("0"))) {
            advice.add(new Advice("tests",
                    "Tests are failing on your screen: " + tests.group(1) + " run, " + tests.group(2)
                            + " failures, " + tests.group(3) + " errors. Fix errors (context/infrastructure) "
                            + "before failures (behaviour) - in a migration, context errors usually mean a "
                            + "property rename or a missing auto-configuration import."));
        }

        Matcher build = BUILD_RESULT.matcher(screenText);
        if (build.find()) {
            if (build.group(1).equalsIgnoreCase("SUCCESS")) {
                advice.add(new Advice("build",
                        "BUILD SUCCESS — that looks right! Nice. Next step: run the tests before moving on:\n"
                                + "```bash\nmvn -q test\n```\n"
                                + "If they go green too, that is a good commit checkpoint."));
            } else if (advice.isEmpty()) {
                advice.add(new Advice("build",
                        "BUILD FAILURE on your screen. Scroll to the first [ERROR] — later ones are usually fallout "
                                + "from the first. Fix that one, then compile again:\n```bash\nmvn -q compile\n```"));
            }
        }

        Matcher port = PORT_IN_USE.matcher(screenText);
        if (port.find()) {
            advice.add(new Advice("runtime",
                    "Port " + (port.group(1) == null ? "" : port.group(1) + " ") + "is already in use - "
                            + "an old instance is probably still running. Stop it or start with --server.port=0."));
        }

        if (BEAN_ERROR.matcher(screenText).find()) {
            advice.add(new Advice("runtime",
                    "Spring context failed to start on your screen. In Boot 3 migrations check, in order: "
                            + "AutoConfiguration.imports (spring.factories no longer registers auto-config), "
                            + "renamed properties (spring.data.redis, spring.sql.init), and SecurityFilterChain beans."));
        } else {
            Matcher exception = EXCEPTION.matcher(screenText);
            if (exception.find() && STACK_TRACE.matcher(screenText).find()) {
                advice.add(new Advice("runtime",
                        "I can see a stack trace on your screen: " + exception.group(1)
                                + (exception.group(2) == null ? "" : " - " + exception.group(2).strip())
                                + ". Read the first 'Caused by' line; that is the real failure, the rest is wrapping."));
            }
        }
        return advice;
    }
}
