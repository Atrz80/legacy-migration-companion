package com.arengineering.migrationcompanion.advisor;

import com.arengineering.migrationcompanion.CompanionProperties;
import com.arengineering.migrationcompanion.rules.Checklist;
import com.arengineering.migrationcompanion.rules.Finding;
import com.arengineering.migrationcompanion.screen.ScreenTextAnalyzer;
import com.arengineering.migrationcompanion.watch.ProjectWatcher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The advisor. Two entry points, same honesty rule — the reply always says
 * which brain spoke:
 *
 * <ul>
 *   <li>{@link #adviseOnScreen} — the proactive pair-programming flow. When
 *       the screen watcher sees a relevant change, the local Ollama model is
 *       asked first, with the OCR text, the rule reading and the project
 *       findings as context. If Ollama is unreachable (not installed, model
 *       not pulled, timeout), the rule engine answers instead and the source
 *       says {@code rules}. AI is never faked.</li>
 *   <li>{@link #ask} — the optional side-panel chat.</li>
 * </ul>
 */
@Service
public class AdvisorService {

    private static final Logger log = LoggerFactory.getLogger(AdvisorService.class);

    private final CompanionProperties properties;
    private final ProjectWatcher watcher;
    private final WebClient webClient;

    public AdvisorService(CompanionProperties properties, ProjectWatcher watcher) {
        this.properties = properties;
        this.watcher = watcher;
        this.webClient = WebClient.builder().baseUrl(properties.ollama().baseUrl()).build();
    }

    /**
     * source is "ollama:<model>" when the local LLM answered, "rules"
     * otherwise. mood drives the panel avatar; searchQuery is set only when
     * the companion admitted uncertainty and suggested checking online (it
     * never searches by itself and never claims it did).
     */
    public record Answer(String source, String text, String mood, String searchQuery) {
        public Answer(String source, String text) {
            this(source, text, ScreenAdvicePrompt.moodFor(text, false), null);
        }

        public boolean fromAi() {
            return source != null && source.startsWith("ollama:");
        }
    }

    /**
     * Proactive advice for a relevant change seen on screen. Called by the
     * screen watcher without the developer asking anything.
     */
    public Answer adviseOnScreen(String relevantScreenText, List<ScreenTextAnalyzer.Advice> ruleAdvice) {
        List<Finding> findings = watcher.findings();
        if (properties.screen().aiEnabled() && properties.ollama().enabled()) {
            try {
                String text = chat(ScreenAdvicePrompt.systemPrompt(),
                        ScreenAdvicePrompt.userPrompt(relevantScreenText, ruleAdvice, findings));
                ScreenAdvicePrompt.Parsed parsed = ScreenAdvicePrompt.parse(text);
                if (!parsed.text().isBlank()) {
                    return new Answer("ollama:" + properties.ollama().model(),
                            parsed.text(), parsed.mood(), parsed.searchQuery());
                }
                log.debug("Ollama returned an empty screen advice; falling back to rules.");
            } catch (Exception e) {
                // Ollama not running / model missing / timeout: honest fallback.
                log.debug("Ollama unreachable for screen advice ({}); falling back to rules.", e.getMessage());
            }
        }
        String fallback = ScreenAdvicePrompt.fallbackAdvice(relevantScreenText, ruleAdvice, findings);
        boolean unsure = ruleAdvice == null || ruleAdvice.isEmpty();
        return new Answer("rules", fallback,
                ScreenAdvicePrompt.moodFor(fallback, unsure),
                unsure ? ScreenAdvicePrompt.searchQueryFor(relevantScreenText) : null);
    }

    public Answer ask(String question) {
        if (properties.ollama().enabled()) {
            try {
                String text = chat(
                        "You are a senior Java engineer pair-migrating a legacy Spring Boot / Java app. "
                                + "Be concrete and brief. "
                                + (watcher.projectScanEnabled()
                                        ? "Current findings:\n" + findingsSummary()
                                        : "Screen-only mode: no local project scan; answer from the question and general migration knowledge."),
                        question == null ? "" : question);
                if (text != null && !text.isBlank()) {
                    return new Answer("ollama:" + properties.ollama().model(), text.strip());
                }
            } catch (Exception ignored) {
                // Ollama not running: fall through to the rule-based advisor.
            }
        }
        return new Answer("rules", ruleBasedAnswer(question));
    }

    private String chat(String systemPrompt, String userPrompt) {
        Map<String, Object> body = Map.of(
                "model", properties.ollama().model(),
                "stream", false,
                "options", Map.of("temperature", 0.2),
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt)));
        Map<?, ?> response = webClient.post()
                .uri("/api/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .retrieve()
                .bodyToMono(Map.class)
                .timeout(Duration.ofSeconds(properties.ollama().timeoutSeconds()))
                .block();
        if (response == null) return null;
        Object message = response.get("message");
        if (message instanceof Map<?, ?> map && map.get("content") instanceof String content) {
            return content;
        }
        return null;
    }

    String ruleBasedAnswer(String question) {
        List<Finding> findings = watcher.findings();
        Checklist checklist = watcher.checklist();
        String q = question == null ? "" : question.toLowerCase();

        if (findings.isEmpty()) {
            return watcher.projectScanEnabled()
                    ? "No findings open. " + checklist.nextStep()
                    : "Screen-only mode: no local project scan, so I advise from what appears on your "
                            + "screen. Keep coding where your code lives (Codespaces, remote IDE, local "
                            + "editor) and watch the advice cards; ask me about a specific error you see.";
        }
        // "what about javax / security / properties...?" -> findings of that category
        for (Checklist.Item item : checklist.items()) {
            String keyword = item.category().toLowerCase().split(" ")[0];
            if (q.contains(keyword) || q.contains(item.label().toLowerCase().split(" ")[0])) {
                List<Finding> inCategory = findings.stream()
                        .filter(f -> f.category().equals(item.category())).toList();
                if (inCategory.isEmpty()) return item.label() + ": done, nothing left there.";
                return item.label() + " - " + inCategory.size() + " open:\n" + describe(inCategory, 5);
            }
        }
        if (q.contains("blocker") || q.contains("worst") || q.contains("first")) {
            List<Finding> blockers = findings.stream()
                    .filter(f -> f.severity() == Finding.Severity.BLOCKER).toList();
            if (blockers.isEmpty()) return "No blockers. " + checklist.nextStep();
            return blockers.size() + " blocker(s). Start here:\n" + describe(blockers, 5);
        }
        // Default: status + next step + top findings.
        return "Status: " + findings.size() + " finding(s), " + checklist.blockers() + " blocker(s). "
                + checklist.nextStep() + "\nTop of the list:\n" + describe(findings, 5)
                + "\n(No local LLM reachable, so this answer comes from the rule engine. "
                + "Start Ollama for free-form advice.)";
    }

    private String describe(List<Finding> findings, int max) {
        return findings.stream().limit(max)
                .map(f -> "- [" + f.severity() + "] " + f.file() + ":" + f.line() + " " + f.ruleId()
                        + "\n  " + f.explanation() + "\n  Do: " + f.recommendedStep())
                .collect(Collectors.joining("\n"));
    }

    private String findingsSummary() {
        return describe(watcher.findings(), 30);
    }
}
