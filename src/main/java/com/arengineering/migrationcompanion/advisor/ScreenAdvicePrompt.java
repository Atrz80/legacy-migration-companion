package com.arengineering.migrationcompanion.advisor;

import com.arengineering.migrationcompanion.rules.Finding;
import com.arengineering.migrationcompanion.screen.ScreenTextAnalyzer;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Builds the proactive screen-advice prompt for the local LLM and the
 * rule-based fallback text. Pure functions, unit-tested without Ollama.
 *
 * <p>The model is told to act like a pair programmer looking over the
 * developer's shoulder: say what it sees, what to do now, and give a
 * copy-paste snippet only when one clearly applies. It must ground itself
 * in the OCR text and the rule findings, and admit OCR uncertainty instead
 * of inventing file names or line numbers it cannot see.
 */
public final class ScreenAdvicePrompt {

    static final int MAX_ADVICE_CHARS = 1600;

    /**
     * Parsed advice: the text to show (meta lines stripped), the avatar mood
     * it implies, and — only when the companion admitted uncertainty — a web
     * search query the panel can offer as a "Check online" button.
     */
    public record Parsed(String text, String mood, boolean unsure, String searchQuery) {
    }

    private ScreenAdvicePrompt() {
    }

    public static String systemPrompt() {
        return "You are a friendly senior Java engineer pair-programming a legacy Spring Boot / Java migration, "
                + "sitting next to the developer like a companion, not a report generator. "
                + "You watch their screen (OCR text) and speak up on your own when something relevant appears. "
                + "The code may live in GitHub Codespaces, a remote IDE or a browser: you only see the screen, "
                + "never the disk, so infer the context (editor, terminal, browser, error) from the OCR text alone.\n"
                + "Talk like a pair programmer, short and warm, at most 120 words, in this shape:\n"
                + "I see: <what just appeared on screen, one sentence>\n"
                + "Try this: <the concrete next step, one or two sentences>\n"
                + "Then, only if a code fix or a command clearly applies, a short fenced code block to copy and paste.\n"
                + "Examples of the tone: a javax/Hibernate import -> 'that javax should already be jakarta, paste this import'; "
                + "BUILD SUCCESS -> celebrate briefly ('That looks right!') and propose the next step, e.g. running the tests "
                + "with the exact command in a code block; a compilation error -> the fix plus 'then compile again' with the command.\n"
                + "Ground everything in the OCR text and findings given. OCR can misread characters: "
                + "do not invent file names, line numbers or APIs you cannot see. "
                + "If the visible change looks harmless, say so briefly instead of inventing a problem.\n"
                + "Honesty about uncertainty: if you are not sure the advice is right for this exact version or API, "
                + "say 'Not sure about this one — let me check' in the Try this line, and end your reply with exactly two extra lines:\n"
                + "Confidence: unsure\n"
                + "Search: <short web search query that would settle it>\n"
                + "Never claim you already searched the internet: you cannot. The Search line only suggests what to look up.";
    }

    public static String userPrompt(String relevantScreenText,
                                    List<ScreenTextAnalyzer.Advice> ruleAdvice,
                                    List<Finding> findings) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("New relevant text that just appeared on the developer's screen (OCR):\n")
                .append("----\n").append(relevantScreenText).append("\n----\n");
        if (ruleAdvice != null && !ruleAdvice.isEmpty()) {
            prompt.append("Rule-engine reading of the screen:\n");
            ruleAdvice.forEach(a -> prompt.append("- ").append(a.message()).append('\n'));
        }
        if (findings != null && !findings.isEmpty()) {
            prompt.append("Open migration findings in the project (top ")
                    .append(Math.min(findings.size(), 10)).append("):\n");
            findings.stream().limit(10).forEach(f -> prompt
                    .append("- [").append(f.severity()).append("] ").append(f.file()).append(':').append(f.line())
                    .append(' ').append(f.ruleId()).append(" - ").append(f.explanation())
                    .append(" Do: ").append(f.recommendedStep()).append('\n'));
        } else {
            prompt.append("No local project scan (screen-only mode): advise from the screen text alone.\n");
        }
        prompt.append("Give the proactive advice now.");
        return prompt.toString();
    }

    /** Clean a raw model reply: trim, drop leading chatter fences, cap length. */
    public static String cleanAdvice(String raw) {
        if (raw == null) return "";
        String text = raw.strip();
        // Some small models wrap the whole answer in a code fence; unwrap that,
        // but keep inner snippet fences intact.
        if (text.startsWith("```") && text.endsWith("```")
                && text.indexOf("```", 3) == text.length() - 3) {
            text = text.substring(3, text.length() - 3).strip();
            int firstNewline = text.indexOf('\n');
            if (firstNewline > 0 && text.substring(0, firstNewline).matches("[a-zA-Z]*")) {
                text = text.substring(firstNewline + 1).strip();
            }
        }
        if (text.length() > MAX_ADVICE_CHARS) {
            text = text.substring(0, MAX_ADVICE_CHARS).strip() + " …";
        }
        return text;
    }


    /**
     * Parse a raw model reply: strip the Confidence/Search meta lines, decide
     * the avatar mood, and keep the suggested search query only when the
     * model actually admitted uncertainty.
     */
    public static Parsed parse(String raw) {
        String text = cleanAdvice(raw);
        boolean unsure = false;
        String search = null;
        StringBuilder kept = new StringBuilder();
        for (String line : text.lines().toList()) {
            String trimmed = line.strip();
            String lower = trimmed.toLowerCase(Locale.ROOT);
            if (lower.startsWith("confidence:")) {
                unsure = lower.contains("unsure") || lower.contains("low");
                continue;
            }
            if (lower.startsWith("search:")) {
                search = trimmed.substring(trimmed.indexOf(':') + 1).strip();
                continue;
            }
            kept.append(line).append('\n');
        }
        text = kept.toString().strip();
        if (!unsure && text.toLowerCase(Locale.ROOT).contains("not sure")) unsure = true;
        if (!unsure) search = null;
        if (search != null && (search.isBlank() || search.length() > 160)) {
            search = search.isBlank() ? null : search.substring(0, 160).strip();
        }
        return new Parsed(text, moodFor(text, unsure), unsure, search);
    }

    /** Avatar mood implied by an advice text. */
    public static String moodFor(String text, boolean unsure) {
        if (unsure) return "doubting";
        String lower = text == null ? "" : text.toLowerCase(Locale.ROOT);
        if (lower.contains("build success") || lower.contains("that looks right")
                || lower.contains("tests passed") || lower.contains("all green")) return "happy";
        if (lower.contains("compilation error") || lower.contains("build failure")
                || lower.contains("exception") || lower.contains("careful")
                || lower.contains("tests are failing") || lower.contains("already in use")) return "alert";
        return "watching";
    }

    /**
     * A web search query derived from the screen text itself, for the honest
     * fallback when no rule matched. Sanitised and capped; null when there is
     * nothing sensible to search for.
     */
    public static String searchQueryFor(String screenText) {
        if (screenText == null) return null;
        String first = screenText.lines().map(String::strip)
                .filter(l -> l.length() >= 8).findFirst().orElse("");
        String query = first.replaceAll("[^\\p{L}\\p{N} ._:/\\-]", " ")
                .replaceAll("\\s+", " ").strip();
        if (query.length() < 8) return null;
        if (query.length() > 120) query = query.substring(0, 120).strip();
        return query + " Spring Boot migration";
    }

    /**
     * Honest fallback when no local model answers: the rule reading of the
     * screen plus the next project step. Never dressed up as AI.
     */
    public static String fallbackAdvice(String relevantScreenText,
                                        List<ScreenTextAnalyzer.Advice> ruleAdvice,
                                        List<Finding> findings) {
        StringBuilder text = new StringBuilder();
        if (ruleAdvice != null && !ruleAdvice.isEmpty()) {
            text.append(ruleAdvice.stream()
                    .map(ScreenTextAnalyzer.Advice::message)
                    .collect(Collectors.joining("\n")));
        } else {
            String firstLine = relevantScreenText == null ? "" : relevantScreenText.lines()
                    .findFirst().orElse("");
            text.append("I see something change on your screen");
            if (!firstLine.isBlank()) text.append(": ").append(firstLine);
            text.append(". Not sure about this one — no rule of mine matched it, "
                    + "so let me check online before I guess.");
        }
        if (findings != null && !findings.isEmpty()) {
            Finding top = findings.get(0);
            text.append("\nNext open finding: [").append(top.severity()).append("] ")
                    .append(top.file()).append(':').append(top.line()).append(' ')
                    .append(top.ruleId()).append(" - ").append(top.recommendedStep());
            if (top.suggestedCode() != null && !top.suggestedCode().isBlank()) {
                text.append("\n```java\n").append(top.suggestedCode().strip()).append("\n```");
            }
        }
        return text.toString();
    }
}
