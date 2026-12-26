package com.arengineering.migrationcompanion.screen;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Pure diffing of successive OCR snapshots of the screen.
 *
 * <p>The pair-programming flow must react to what <em>changed</em> while the
 * developer types, not re-advise on everything that happens to be visible.
 * This class normalises OCR lines, computes the lines that are new compared
 * with the previous snapshot, keeps only the lines that look relevant to a
 * Java migration (errors, failing tests, code being edited, build output)
 * and fingerprints them so the caller can dedupe/cooldown advice.
 *
 * <p>Lines belonging to the companion's own side panel are filtered out, so
 * advice shown on screen never triggers more advice about itself.
 *
 * <p>Kept free of AWT/OCR so it is fully unit-testable with simulated OCR.
 */
public final class ScreenChangeDetector {

    /** Result of diffing two OCR snapshots. */
    public record Change(List<String> addedLines, List<String> relevantLines, String fingerprint) {
        public boolean hasRelevantChange() {
            return !relevantLines.isEmpty();
        }

        /** Relevant lines joined for analysis / prompting, capped in size. */
        public String relevantText(int maxChars) {
            String joined = String.join("\n", relevantLines);
            return joined.length() <= maxChars ? joined : joined.substring(0, maxChars);
        }
    }

    private static final Pattern RELEVANT = Pattern.compile(
            "(?i)(error|exception|failed|failure|cannot|does not exist|no qualifying bean|"
                    + "unsatisfied|beancreation|application failed|tests run|build (success|failure)|"
                    + "already in use|stack ?trace|caused by|warning|deprecated|"
                    + "javax\\.|jakarta\\.|websecurityconfigureradapter|antmatchers|authorizeRequests|"
                    + "spring\\.factories|import\\s+[\\w.]+;|@(Entity|Service|RestController|Controller|"
                    + "Configuration|Bean|Autowired|Override|Test|MockBean|MockitoBean)\\b|"
                    + "public\\s+(class|interface|record|enum)\\b|private\\s+[\\w<>]+\\s+\\w+\\s*[;=]|"
                    + "\\.java:\\d+|\\[ERROR\\]|\\[WARNING\\]|cannot find symbol|"
                    + "compilation error|symbol:\\s|location:\\s|mvn |gradle|BUILD FAILED)");

    /** The companion's own panel text: never advise on ourselves. */
    private static final Pattern OWN_PANEL = Pattern.compile(
            "(?i)(legacy migration companion|live advice|migration checklist|open findings|"
                    + "pause screen watching|resume screen watching|validate build|"
                    + "screen watching|you code, it watches|float|screen-only pair|"
                    + "check online|not sure about this one|let me check|hey, i am watching|"
                    + "\\[ai ·|\\[rules —|thinking\\.\\.\\.|watching your screen)");

    private ScreenChangeDetector() {
    }

    /** Normalised, de-duplicated lines of one OCR snapshot, order preserved. */
    public static List<String> normalize(String ocrText) {
        Set<String> lines = new LinkedHashSet<>();
        if (ocrText == null) return List.of();
        for (String raw : ocrText.split("\\R")) {
            String line = raw.replaceAll("\\s+", " ").strip();
            if (line.length() < 4) continue;
            if (OWN_PANEL.matcher(line).find()) continue;
            lines.add(line);
        }
        return List.copyOf(lines);
    }

    /**
     * Diff {@code currentOcr} against {@code previousOcr}. Only lines that
     * were not visible before count as a change; among those, only relevant
     * lines are worth waking the advisor for.
     */
    public static Change diff(String previousOcr, String currentOcr) {
        Set<String> before = new LinkedHashSet<>(normalize(previousOcr));
        List<String> added = new ArrayList<>();
        for (String line : normalize(currentOcr)) {
            if (!before.contains(line)) added.add(line);
        }
        List<String> relevant = added.stream()
                .filter(line -> RELEVANT.matcher(line).find())
                .toList();
        return new Change(List.copyOf(added), relevant, fingerprint(relevant));
    }

    /** Stable fingerprint of the relevant change, for dedupe/cooldown. */
    public static String fingerprint(List<String> relevantLines) {
        if (relevantLines.isEmpty()) return "none";
        // Sort so the same error re-OCR'd in a slightly different order
        // still counts as the same situation.
        List<String> sorted = relevantLines.stream().sorted().toList();
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(String.join("\n", sorted).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash).substring(0, 16);
        } catch (NoSuchAlgorithmException e) {
            return Integer.toHexString(sorted.hashCode());
        }
    }
}
