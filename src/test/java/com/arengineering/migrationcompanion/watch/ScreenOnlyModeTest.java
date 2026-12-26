package com.arengineering.migrationcompanion.watch;

import com.arengineering.migrationcompanion.CompanionProperties;
import com.arengineering.migrationcompanion.advisor.AdvisorService;
import com.arengineering.migrationcompanion.advisor.ScreenAdvicePrompt;
import com.arengineering.migrationcompanion.rules.RuleEngine;
import com.arengineering.migrationcompanion.screen.ScreenTextAnalyzer;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Screen pair programming must work with no code on this disk (Codespaces /
 * remote IDE): no project-dir, or a missing one, never blocks startup or
 * advice. The local scan is optional extra context only.
 */
class ScreenOnlyModeTest {

    private static CompanionProperties properties(Path projectDir) {
        return new CompanionProperties(projectDir, null,
                new CompanionProperties.Ollama(false, null, null, 0),
                new CompanionProperties.Screen(true, 10, 120, 20, true, null),
                null);
    }

    @Test
    void noProjectDirMeansScreenOnlyAndWatcherStartsIdle() {
        CompanionProperties props = properties(null);
        assertFalse(props.hasProjectDir());

        ProjectWatcher watcher = new ProjectWatcher(props, new RuleEngine());
        watcher.start(); // must not throw, scan, or block
        assertFalse(watcher.projectScanEnabled());
        assertNull(watcher.projectDir());
        assertTrue(watcher.findings().isEmpty());
        assertTrue(watcher.migrationPath().contains("screen-only"));
        assertTrue(watcher.events().blockFirst().message().contains("Screen-only"));
        watcher.rescan(java.util.Set.of("Account.java")); // no-op, no crash
    }

    @Test
    void blankAndMissingProjectDirAreScreenOnlyToo() {
        assertFalse(properties(Path.of("")).hasProjectDir());
        ProjectWatcher watcher = new ProjectWatcher(
                properties(Path.of("/no/such/project-dir-xyz")), new RuleEngine());
        watcher.start();
        assertFalse(watcher.projectScanEnabled());
        assertTrue(watcher.findings().isEmpty());
    }

    @Test
    void promptWithoutFindingsAdvisesFromScreenAlone() {
        String prompt = ScreenAdvicePrompt.userPrompt(
                "[ERROR] package javax.persistence does not exist\ncannot find symbol",
                List.of(new ScreenTextAnalyzer.Advice("compilation", "Jakarta rename needed")),
                List.of());
        assertTrue(prompt.contains("screen-only"));
        assertTrue(prompt.contains("advise from the screen text alone"));
        assertFalse(prompt.contains("No open migration findings"));
        assertTrue(ScreenAdvicePrompt.systemPrompt().contains("Codespaces"));
        assertTrue(ScreenAdvicePrompt.systemPrompt().contains("never the disk"));
    }

    @Test
    void advisorAnswersInScreenOnlyModeWithoutOllama() {
        CompanionProperties props = properties(null);
        ProjectWatcher watcher = new ProjectWatcher(props, new RuleEngine());
        watcher.start();
        AdvisorService advisor = new AdvisorService(props, watcher);
        AdvisorService.Answer answer = advisor.ask("what should I do first?");
        assertEquals("rules", answer.source());
        assertTrue(answer.text().contains("Screen-only mode"));
        // Proactive screen advice also works with zero findings.
        AdvisorService.Answer screen = advisor.adviseOnScreen(
                "[ERROR] package javax.persistence does not exist",
                List.of(new ScreenTextAnalyzer.Advice("compilation",
                        "That is the Jakarta rename - change it to jakarta.persistence")));
        assertEquals("rules", screen.source());
        assertTrue(screen.text().contains("jakarta.persistence"));
    }
}
