package com.arengineering.migrationcompanion;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;

@ConfigurationProperties(prefix = "companion")
public record CompanionProperties(
        Path projectDir,
        String validationCommand,
        Ollama ollama,
        Screen screen,
        Target target) {

    /** Local LLM (Ollama). Used proactively for screen advice and for chat. */
    public record Ollama(boolean enabled, String baseUrl, String model, int timeoutSeconds) {
    }

    /**
     * Live screen watching: the pair-programming flow. Off by default for
     * privacy; one flag turns it on (--companion.screen.enabled=true).
     * Everything stays on this machine: capture -> local OCR -> local LLM.
     *
     * @param enabled             master switch (opt-in)
     * @param intervalSeconds     how often the screen is captured and OCR'd
     * @param cooldownSeconds     same visible situation is advised at most once per window
     * @param minAdviceGapSeconds minimum gap between any two advice cards
     * @param aiEnabled           ask the local LLM for screen advice (rules fallback if unreachable)
     * @param tesseractPath       tesseract executable (name on PATH or full path, e.g. on Windows)
     */
    public record Screen(boolean enabled, int intervalSeconds, int cooldownSeconds,
                         int minAdviceGapSeconds, boolean aiEnabled, String tesseractPath) {
    }

    /** Migration destination. 0 = auto (next step from what is detected). */
    public record Target(int boot, int java) {
    }

    /** True only when a local project directory was explicitly configured. */
    public boolean hasProjectDir() {
        return projectDir != null;
    }

    public CompanionProperties {
        // Screen-only pair programming is the main mode: the code may live in
        // GitHub Codespaces or any remote IDE, so a local project directory
        // is OPTIONAL context, never a requirement. Blank = screen-only.
        if (projectDir != null && projectDir.toString().isBlank()) projectDir = null;
        if (validationCommand == null || validationCommand.isBlank()) validationCommand = "mvn -o -q compile";
        if (ollama == null) ollama = new Ollama(true, "http://localhost:11434", "qwen2.5-coder:1.5b", 45);
        if (ollama.baseUrl() == null || ollama.baseUrl().isBlank())
            ollama = new Ollama(ollama.enabled(), "http://localhost:11434", ollama.model(), ollama.timeoutSeconds());
        if (ollama.model() == null || ollama.model().isBlank())
            ollama = new Ollama(ollama.enabled(), ollama.baseUrl(), "qwen2.5-coder:1.5b", ollama.timeoutSeconds());
        if (ollama.timeoutSeconds() < 5)
            ollama = new Ollama(ollama.enabled(), ollama.baseUrl(), ollama.model(), 45);
        if (screen == null) screen = new Screen(false, 10, 120, 20, true, "tesseract");
        int interval = Math.max(3, screen.intervalSeconds());
        int cooldown = Math.max(0, screen.cooldownSeconds());
        int gap = Math.max(0, screen.minAdviceGapSeconds());
        String tesseract = (screen.tesseractPath() == null || screen.tesseractPath().isBlank())
                ? "tesseract" : screen.tesseractPath();
        screen = new Screen(screen.enabled(), interval, cooldown, gap, screen.aiEnabled(), tesseract);
        if (target == null) target = new Target(0, 0);
    }
}
