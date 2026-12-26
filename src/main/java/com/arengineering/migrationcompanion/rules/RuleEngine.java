package com.arengineering.migrationcompanion.rules;

import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Scans a project tree and applies every rule in {@link RuleCatalog}. */
@Component
public class RuleEngine {

    private static final Set<String> SCANNED_EXTENSIONS = Set.of(".java", ".xml", ".gradle", ".yml", ".yaml", ".properties");
    private static final Set<String> SKIPPED_DIRS = Set.of("target", "build", ".git", "node_modules", ".idea");
    private static final Pattern BOOT2_PARENT = Pattern.compile(
            "spring-boot-starter-parent</artifactId>\\s*<version>(2\\.[^<]+)</version>", Pattern.DOTALL);

    private final List<MigrationRule> allRules = RuleCatalog.all();
    private volatile MigrationPath path = new MigrationPath(2, 3, 8, 21);

    public void setPath(MigrationPath path) { this.path = path; }
    public MigrationPath path() { return path; }

    private List<MigrationRule> rules() {
        Set<String> applicable = path.applicableRulePaths();
        return allRules.stream().filter(r -> applicable.contains(r.path())).toList();
    }

    public List<Finding> scan(Path projectDir) {
        if (!Files.isDirectory(projectDir)) return List.of();
        List<Finding> findings = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(projectDir)) {
            walk.filter(Files::isRegularFile)
                .filter(p -> !isSkipped(projectDir, p))
                .filter(this::isScanned)
                .sorted()
                .forEach(p -> findings.addAll(scanFile(projectDir, p)));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot scan " + projectDir, e);
        }
        findings.sort(Comparator.comparing(Finding::severity).thenComparing(Finding::file).thenComparingInt(Finding::line));
        return findings;
    }

    public List<Finding> scanFile(Path projectDir, Path file) {
        String relative = projectDir.relativize(file).toString();
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return List.of(); // unreadable/binary file: skip, never crash the watcher
        }
        List<Finding> findings = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            for (MigrationRule rule : rules()) {
                if (rule.id().equals("boot2-parent")) continue; // handled below, spans lines
                if (rule.matches(line)) {
                    findings.add(new Finding(rule.id(), rule.category(), rule.severity(),
                            relative, i + 1, line.trim(), rule.explanation(), rule.recommendedStep(),
                            SnippetFactory.forFinding(rule.id(), line)));
                }
            }
        }
        if (file.getFileName().toString().equals("pom.xml")) {
            var matcher = BOOT2_PARENT.matcher(String.join("\n", lines));
            if (matcher.find()) {
                MigrationRule rule = allRules.stream().filter(r -> r.id().equals("boot2-parent")).findFirst().orElseThrow();
                int lineNo = 1 + (int) String.join("\n", lines).substring(0, matcher.start()).chars().filter(c -> c == '\n').count();
                findings.add(new Finding(rule.id(), rule.category(), rule.severity(), relative, lineNo,
                        "spring-boot-starter-parent " + matcher.group(1), rule.explanation(), rule.recommendedStep(),
                        SnippetFactory.forFinding(rule.id(), "")));
            }
        }
        if (file.getFileName().toString().equals("spring.factories")) {
            String content = String.join("\n", lines);
            if (content.contains("EnableAutoConfiguration")) {
                // already caught by the line rule; nothing extra
            } else if (!content.isBlank()) {
                findings.add(new Finding("spring-factories-file", RuleCatalog.BOOT3, Finding.Severity.INFO,
                        relative, 1, "spring.factories",
                        "spring.factories still exists. Only auto-configuration moved out; other keys still work, but check each one.",
                        "Verify every key in this file against the Boot 3 migration guide.", ""));
            }
        }
        return findings;
    }

    private boolean isScanned(Path p) {
        String name = p.getFileName().toString();
        if (name.equals("spring.factories") || name.equals("pom.xml") || name.equals("build.gradle")) return true;
        return SCANNED_EXTENSIONS.stream().anyMatch(name::endsWith);
    }

    private boolean isSkipped(Path root, Path p) {
        Path rel = root.relativize(p);
        for (Path part : rel) {
            if (SKIPPED_DIRS.contains(part.toString())) return true;
        }
        return false;
    }
}
