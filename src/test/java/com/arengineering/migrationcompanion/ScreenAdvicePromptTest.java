package com.arengineering.migrationcompanion;

import com.arengineering.migrationcompanion.advisor.ScreenAdvicePrompt;
import com.arengineering.migrationcompanion.rules.Finding;
import com.arengineering.migrationcompanion.screen.ScreenTextAnalyzer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScreenAdvicePromptTest {

    private static final Finding FINDING = new Finding(
            "jakarta-persistence", "Jakarta namespace", Finding.Severity.BLOCKER,
            "src/main/java/Account.java", 3,
            "import javax.persistence.Entity;",
            "javax.persistence was renamed to jakarta.persistence in Boot 3.",
            "Change the import to jakarta.persistence.",
            "import jakarta.persistence.Entity;");

    @Test
    void promptCarriesOcrRuleReadingAndFindings() {
        String prompt = ScreenAdvicePrompt.userPrompt(
                "[ERROR] package javax.persistence does not exist",
                List.of(new ScreenTextAnalyzer.Advice("compilation", "Jakarta rename needed")),
                List.of(FINDING));
        assertTrue(prompt.contains("javax.persistence does not exist"));
        assertTrue(prompt.contains("Jakarta rename needed"));
        assertTrue(prompt.contains("src/main/java/Account.java:3"));
        assertTrue(prompt.contains("jakarta-persistence"));
    }

    @Test
    void systemPromptDemandsPairProgrammingShapeAndHonesty() {
        String system = ScreenAdvicePrompt.systemPrompt();
        assertTrue(system.contains("I see:"));
        assertTrue(system.contains("Try this:"));
        assertTrue(system.contains("do not invent"));
        // Companion tone + honest uncertainty protocol.
        assertTrue(system.contains("pair programmer"));
        assertTrue(system.contains("Not sure about this one"));
        assertTrue(system.contains("Confidence: unsure"));
        assertTrue(system.contains("Search:"));
        assertTrue(system.contains("Never claim you already searched"));
    }

    @Test
    void cleanAdviceUnwrapsWholeAnswerFenceButKeepsSnippet() {
        String raw = "```\nI see: a javax error.\nTry this: rename it.\n```";
        assertEquals("I see: a javax error.\nTry this: rename it.", ScreenAdvicePrompt.cleanAdvice(raw));

        String withSnippet = "I see: a javax error.\nTry this: rename it.\n```java\nimport jakarta.persistence.Entity;\n```";
        assertEquals(withSnippet, ScreenAdvicePrompt.cleanAdvice(withSnippet));
    }

    @Test
    void cleanAdviceCapsRunawayModelOutput() {
        String cleaned = ScreenAdvicePrompt.cleanAdvice("x".repeat(5000));
        assertTrue(cleaned.length() <= 1602, String.valueOf(cleaned.length()));
        assertEquals("", ScreenAdvicePrompt.cleanAdvice(null));
        assertEquals("", ScreenAdvicePrompt.cleanAdvice("   "));
    }

    @Test
    void fallbackIsRuleAdvicePlusNextFindingWithSnippet() {
        String fallback = ScreenAdvicePrompt.fallbackAdvice(
                "[ERROR] package javax.persistence does not exist",
                List.of(new ScreenTextAnalyzer.Advice("compilation",
                        "That is the Jakarta rename - change it to jakarta.persistence")),
                List.of(FINDING));
        assertTrue(fallback.contains("jakarta.persistence"));
        assertTrue(fallback.contains("Next open finding"));
        assertTrue(fallback.contains("```java\nimport jakarta.persistence.Entity;\n```"));
    }

    @Test
    void fallbackWithoutRuleMatchStillSaysWhatItSaw() {
        String fallback = ScreenAdvicePrompt.fallbackAdvice(
                "import jakarta.persistence.Entity;", List.of(), List.of());
        assertTrue(fallback.contains("import jakarta.persistence.Entity;"));
        assertTrue(fallback.contains("Not sure about this one"));
    }

    @Test
    void parseStripsUncertaintyMetaAndKeepsSearchQuery() {
        var parsed = ScreenAdvicePrompt.parse(
                "I see: a WebSecurityConfigurerAdapter.\n"
                        + "Try this: Not sure about this one — let me check the exact Boot 3 replacement.\n"
                        + "Confidence: unsure\n"
                        + "Search: WebSecurityConfigurerAdapter removed Spring Security 6 SecurityFilterChain");
        assertTrue(parsed.unsure());
        assertEquals("doubting", parsed.mood());
        assertTrue(parsed.searchQuery().contains("SecurityFilterChain"));
        assertFalse(parsed.text().contains("Confidence:"));
        assertFalse(parsed.text().contains("Search:"));
        assertTrue(parsed.text().contains("Not sure about this one"));
    }

    @Test
    void parseDropsSearchQueryWhenModelIsSure() {
        var parsed = ScreenAdvicePrompt.parse(
                "I see: BUILD SUCCESS. Try this: that looks right, run the tests.\n"
                        + "Search: something the model added anyway");
        assertFalse(parsed.unsure());
        assertNull(parsed.searchQuery());
        assertEquals("happy", parsed.mood());
    }

    @Test
    void moodForCoversHappyAlertAndWatching() {
        assertEquals("happy", ScreenAdvicePrompt.moodFor("BUILD SUCCESS — that looks right!", false));
        assertEquals("alert", ScreenAdvicePrompt.moodFor("I see a compilation error", false));
        assertEquals("watching", ScreenAdvicePrompt.moodFor("I see an import change", false));
        assertEquals("doubting", ScreenAdvicePrompt.moodFor("anything", true));
    }

    @Test
    void searchQueryForDerivesSanitisedQueryFromScreenText() {
        String query = ScreenAdvicePrompt.searchQueryFor(
                "[ERROR] cannot find symbol: class WebSecurityConfigurerAdapter <script>");
        assertNotNull(query);
        assertTrue(query.contains("WebSecurityConfigurerAdapter"));
        assertTrue(query.endsWith("Spring Boot migration"));
        assertFalse(query.contains("<"));
        assertNull(ScreenAdvicePrompt.searchQueryFor("short"));
        assertNull(ScreenAdvicePrompt.searchQueryFor(null));
    }
}
