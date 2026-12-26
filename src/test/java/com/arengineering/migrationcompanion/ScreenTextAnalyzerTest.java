package com.arengineering.migrationcompanion;

import com.arengineering.migrationcompanion.screen.ScreenTextAnalyzer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ScreenTextAnalyzerTest {

    @Test
    void spotsJavaxCompilationErrorInOcrText() {
        var advice = ScreenTextAnalyzer.analyze(
                "[ERROR] Account.java:[3,24] package javax.persistence does not exist\nBUILD FAILURE");
        assertEquals(1, advice.size());
        assertTrue(advice.get(0).message().contains("jakarta.persistence"));
    }

    @Test
    void spotsFailingTests() {
        var advice = ScreenTextAnalyzer.analyze("Tests run: 42, Failures: 3, Errors: 1, Skipped: 0");
        assertTrue(advice.stream().anyMatch(a -> a.kind().equals("tests")));
    }

    @Test
    void spotsStackTraceAndPortInUse() {
        var advice = ScreenTextAnalyzer.analyze(
                "java.lang.IllegalStateException: Port 8080 was already in use\n\tat com.example.App.main(App.java:10)");
        assertTrue(advice.stream().anyMatch(a -> a.message().contains("already in use")));
    }

    @Test
    void quietScreenMeansNoAdvice() {
        assertTrue(ScreenTextAnalyzer.analyze("public class Account { private Long id; }").isEmpty());
        assertTrue(ScreenTextAnalyzer.analyze("").isEmpty());
    }

    @Test
    void javaxAdviceCarriesCopyPasteImportAndCompileCommand() {
        var advice = ScreenTextAnalyzer.analyze("package javax.persistence does not exist");
        assertTrue(advice.get(0).message().contains("javax should already be jakarta"));
        assertTrue(advice.get(0).message().contains("```java\nimport jakarta.persistence.*;"));
        assertTrue(advice.get(0).message().contains("mvn -q compile"));
    }

    @Test
    void buildSuccessCelebratesAndProposesTests() {
        var advice = ScreenTextAnalyzer.analyze("[INFO] BUILD SUCCESS");
        assertEquals(1, advice.size());
        assertTrue(advice.get(0).message().contains("that looks right"));
        assertTrue(advice.get(0).message().contains("mvn -q test"));
    }
}
