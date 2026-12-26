package com.arengineering.migrationcompanion;

import com.arengineering.migrationcompanion.rules.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RuleEngineTest {

    @TempDir Path project;

    private Path write(String relative, String content) throws Exception {
        Path file = project.resolve(relative);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, content);
    }

    @Test
    void detectsJakartaAndSecurityBlockersWithSnippets() throws Exception {
        write("src/main/java/A.java", "import javax.persistence.Entity;\nclass A {}\n");
        write("src/main/java/S.java", "class S extends WebSecurityConfigurerAdapter {}\n");
        RuleEngine engine = new RuleEngine();
        engine.setPath(new MigrationPath(2, 3, 11, 21));
        List<Finding> findings = engine.scan(project);
        assertTrue(findings.stream().anyMatch(f -> f.ruleId().equals("javax-persistence")
                && f.severity() == Finding.Severity.BLOCKER
                && f.suggestedCode().equals("import jakarta.persistence.Entity;")));
        assertTrue(findings.stream().anyMatch(f -> f.ruleId().equals("websecurity-adapter")
                && f.suggestedCode().contains("SecurityFilterChain")));
    }

    @Test
    void boot3To4RulesOnlyApplyOnThatPath() throws Exception {
        write("src/main/java/B.java", "import com.fasterxml.jackson.databind.ObjectMapper;\nclass B {}\n");
        RuleEngine engine = new RuleEngine();
        engine.setPath(new MigrationPath(2, 3, 11, 21));
        assertTrue(engine.scan(project).stream().noneMatch(f -> f.ruleId().equals("jackson2")));
        engine.setPath(new MigrationPath(3, 4, 17, 21));
        assertTrue(engine.scan(project).stream().anyMatch(f -> f.ruleId().equals("jackson2")));
    }

    @Test
    void detectsBoot2ParentAndOldJava() throws Exception {
        write("pom.xml", """
                <project><parent><artifactId>spring-boot-starter-parent</artifactId>
                <version>2.7.18</version></parent>
                <properties><java.version>11</java.version></properties></project>
                """);
        RuleEngine engine = new RuleEngine();
        engine.setPath(new MigrationPath(2, 3, 11, 21));
        List<Finding> findings = engine.scan(project);
        assertTrue(findings.stream().anyMatch(f -> f.ruleId().equals("boot2-parent")));
        assertTrue(findings.stream().anyMatch(f -> f.ruleId().equals("java-version-old")));
    }

    @Test
    void checklistTracksCategories() throws Exception {
        write("src/main/java/A.java", "import javax.servlet.Filter;\nclass A {}\n");
        RuleEngine engine = new RuleEngine();
        engine.setPath(new MigrationPath(2, 3, 11, 21));
        Checklist checklist = Checklist.from(engine.scan(project));
        assertFalse(checklist.items().stream()
                .filter(i -> i.category().equals(RuleCatalog.JAKARTA)).findFirst().orElseThrow().done());
        assertTrue(checklist.nextStep().startsWith("Next:"));
    }

    @Test
    void migrationPathDetectsVersionsAndDefaults() throws Exception {
        write("pom.xml", """
                <project><parent><artifactId>spring-boot-starter-parent</artifactId>
                <version>3.3.5</version></parent>
                <properties><java.version>17</java.version></properties></project>
                """);
        MigrationPath path = MigrationPath.detect(project, 0, 0);
        assertEquals(3, path.currentBoot());
        assertEquals(4, path.targetBoot());
        assertEquals(17, path.currentJava());
        assertEquals(21, path.targetJava());
        assertTrue(path.applicableRulePaths().contains("boot3->4"));
        assertFalse(path.applicableRulePaths().contains("boot2->3"));
    }

    @Test
    void demoProjectProducesFindings() {
        Path demo = Path.of("examples/legacy-demo");
        RuleEngine engine = new RuleEngine();
        engine.setPath(MigrationPath.detect(demo, 0, 0));
        List<Finding> findings = engine.scan(demo);
        assertTrue(findings.size() >= 6, "expected at least 6 findings, got " + findings.size());
    }
}
