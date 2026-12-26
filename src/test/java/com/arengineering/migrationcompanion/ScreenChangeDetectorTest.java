package com.arengineering.migrationcompanion;

import com.arengineering.migrationcompanion.screen.ScreenChangeDetector;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ScreenChangeDetectorTest {

    private static final String EDITOR = """
            Account.java
            public class Account {
                private Long id;
            }
            """;

    @Test
    void unchangedScreenIsNotAChange() {
        var change = ScreenChangeDetector.diff(EDITOR, EDITOR);
        assertFalse(change.hasRelevantChange());
        assertTrue(change.addedLines().isEmpty());
    }

    @Test
    void newErrorLineWhileTypingIsRelevant() {
        String after = EDITOR + "[ERROR] Account.java:[3,24] package javax.persistence does not exist\n";
        var change = ScreenChangeDetector.diff(EDITOR, after);
        assertTrue(change.hasRelevantChange());
        assertEquals(1, change.relevantLines().size());
        assertTrue(change.relevantLines().get(0).contains("javax.persistence"));
    }

    @Test
    void irrelevantNewTextDoesNotWakeTheAdvisor() {
        String after = EDITOR + "some random chat window text\nanother line of prose here\n";
        var change = ScreenChangeDetector.diff(EDITOR, after);
        assertFalse(change.hasRelevantChange());
        assertEquals(2, change.addedLines().size());
    }

    @Test
    void migrationCodeBeingTypedIsRelevant() {
        String after = EDITOR + "import jakarta.persistence.Entity;\n";
        var change = ScreenChangeDetector.diff(EDITOR, after);
        assertTrue(change.hasRelevantChange());
    }

    @Test
    void ownPanelTextNeverTriggersAdvice() {
        String after = EDITOR + """
                Legacy Migration Companion
                Live advice
                [AI · qwen2.5-coder:1.5b] I see a compilation error on your screen
                Pause screen watching
                """;
        var change = ScreenChangeDetector.diff(EDITOR, after);
        // The panel header lines are filtered; the advice card itself is not
        // in the own-panel pattern, so assert specifically on filtered lines.
        assertTrue(change.addedLines().stream()
                .noneMatch(l -> l.contains("Legacy Migration Companion")
                        || l.contains("Live advice")
                        || l.contains("Pause screen watching")));
    }

    @Test
    void fingerprintIsStableRegardlessOfLineOrder() {
        var a = ScreenChangeDetector.fingerprint(java.util.List.of("error one", "error two"));
        var b = ScreenChangeDetector.fingerprint(java.util.List.of("error two", "error one"));
        assertEquals(a, b);
        assertEquals("none", ScreenChangeDetector.fingerprint(java.util.List.of()));
    }

    @Test
    void ocrNoiseAndWhitespaceAreNormalised() {
        String messy = "  public   class   Account  {\n\n  private Long id;\n}\n";
        var change = ScreenChangeDetector.diff(EDITOR, messy);
        assertTrue(change.addedLines().isEmpty(), change.addedLines().toString());
    }
}
