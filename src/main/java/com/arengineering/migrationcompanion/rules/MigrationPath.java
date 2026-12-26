package com.arengineering.migrationcompanion.rules;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A source -> destination migration jump, e.g. Boot 2 -> 3 on Java 8 -> 21.
 * Current versions are detected from pom.xml / build.gradle; the destination
 * is configurable (0 = next step). Rules declare which path they belong to,
 * and only rules on the chosen path are applied. Java migrations only, for now.
 */
public record MigrationPath(int currentBoot, int targetBoot, int currentJava, int targetJava) {

    private static final Pattern POM_PARENT = Pattern.compile(
            "spring-boot-starter-parent</artifactId>\\s*<version>(\\d+)\\.", Pattern.DOTALL);
    private static final Pattern POM_JAVA = Pattern.compile(
            "<java\\.version>(?:1\\.)?(\\d+)</java\\.version>");
    private static final Pattern GRADLE_BOOT = Pattern.compile(
            "org\\.springframework\\.boot['\"]?\\s+version\\s+['\"](\\d+)\\.");
    private static final Pattern GRADLE_JAVA = Pattern.compile(
            "(?:sourceCompatibility|languageVersion)\\D*(?:1\\.)?(\\d+)");

    public static MigrationPath detect(Path projectDir, int targetBoot, int targetJava) {
        int boot = 0;
        int java = 0;
        String pom = read(projectDir.resolve("pom.xml"));
        if (pom != null) {
            boot = firstGroup(POM_PARENT, pom);
            java = firstGroup(POM_JAVA, pom);
        }
        if (boot == 0 || java == 0) {
            String gradle = read(projectDir.resolve("build.gradle"));
            if (gradle == null) gradle = read(projectDir.resolve("build.gradle.kts"));
            if (gradle != null) {
                if (boot == 0) boot = firstGroup(GRADLE_BOOT, gradle);
                if (java == 0) java = firstGroup(GRADLE_JAVA, gradle);
            }
        }
        if (targetBoot == 0) targetBoot = boot == 0 ? 3 : boot + 1;
        if (targetJava == 0) targetJava = java == 0 ? 21 : (java < 17 ? 17 : 21);
        return new MigrationPath(boot, targetBoot, java, targetJava);
    }

    /** Rule path tags that apply to this jump, e.g. boot2->3, boot3->4, java->17. */
    public Set<String> applicableRulePaths() {
        Set<String> paths = new TreeSet<>();
        paths.add("any");
        for (int b = Math.max(currentBoot, 2); b < targetBoot; b++) {
            paths.add("boot" + b + "->" + (b + 1));
        }
        if (currentBoot == 0 && targetBoot >= 3) paths.add("boot2->3");
        if (targetJava >= 17 && currentJava < 17) paths.add("java->17");
        if (targetJava >= 21 && currentJava < 21) paths.add("java->21");
        if (currentJava == 0) {
            paths.add("java->17");
            paths.add("java->21");
        }
        return paths;
    }

    public String describe() {
        return "Spring Boot " + (currentBoot == 0 ? "?" : currentBoot) + " -> " + targetBoot
                + ", Java " + (currentJava == 0 ? "?" : currentJava) + " -> " + targetJava;
    }

    private static int firstGroup(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    private static String read(Path file) {
        try {
            return Files.isRegularFile(file) ? Files.readString(file, StandardCharsets.UTF_8) : null;
        } catch (IOException e) {
            return null;
        }
    }
}
