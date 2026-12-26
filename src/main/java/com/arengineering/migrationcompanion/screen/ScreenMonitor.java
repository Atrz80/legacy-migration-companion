package com.arengineering.migrationcompanion.screen;

import com.arengineering.migrationcompanion.CompanionProperties;
import com.arengineering.migrationcompanion.advisor.AdvisorService;
import com.arengineering.migrationcompanion.watch.ProjectWatcher;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Live screen watching — the pair-programming flow.
 *
 * <p>While the developer writes and acts, this captures the desktop every
 * {@code companion.screen.interval-seconds}, OCRs it locally with Tesseract,
 * diffs the text against the previous snapshot, and when a relevant change
 * appears (an error, failing tests, migration-relevant code) it immediately
 * asks the advisor for proactive advice: the local Ollama model first, the
 * rule engine as an honest fallback. Advice cards land in the side panel on
 * their own; the developer never has to ask, and the companion never types,
 * clicks or edits anything — it only advises.
 *
 * <p>Anti-spam: {@link ScreenChangeDetector} only surfaces new relevant
 * lines, and {@link ScreenAdviceGate} enforces a per-situation cooldown plus
 * a minimum gap between cards.
 *
 * <p>Privacy: off by default, one flag to opt in
 * ({@code --companion.screen.enabled=true}). Captures never leave this
 * machine: screenshot to a temp file, local OCR, local LLM, temp file
 * deleted. Pause/resume any time from the panel; stopping the app stops
 * everything.
 */
@Service
public class ScreenMonitor {

    private static final Logger log = LoggerFactory.getLogger(ScreenMonitor.class);
    private static final int MAX_RELEVANT_CHARS = 3000;

    /** Live state shown in the side panel. */
    public record Status(boolean configured, boolean enabled, boolean paused,
                         int intervalSeconds, int cooldownSeconds,
                         boolean aiEnabled, String model,
                         Instant lastCaptureAt, Instant lastAnalysisAt,
                         String lastSource, String lastError, String activity) {
    }

    private final CompanionProperties properties;
    private final ProjectWatcher watcher;
    private final AdvisorService advisor;
    private final ScreenAdviceGate gate;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "companion-screen");
        t.setDaemon(true);
        return t;
    });

    private volatile boolean paused;
    private volatile String previousOcr = "";
    private volatile Instant lastCaptureAt;
    private volatile Instant lastAnalysisAt;
    private volatile String lastSource = "none yet";
    private volatile String lastError;
    private volatile boolean ocrWarningPublished;
    /** Avatar activity: watching, thinking, happy, doubting, alert, paused, off. */
    private volatile String activity = "off";

    public ScreenMonitor(CompanionProperties properties, ProjectWatcher watcher, AdvisorService advisor) {
        this.properties = properties;
        this.watcher = watcher;
        this.advisor = advisor;
        this.gate = new ScreenAdviceGate(
                Duration.ofSeconds(properties.screen().cooldownSeconds()),
                Duration.ofSeconds(properties.screen().minAdviceGapSeconds()));
    }

    @PostConstruct
    void start() {
        if (!properties.screen().enabled()) {
            log.info("Screen watching disabled (opt-in: --companion.screen.enabled=true).");
            return;
        }
        if (GraphicsEnvironment.isHeadless()) {
            lastError = "No desktop available (headless); screen advice is off.";
            watcher.publish("screen", "Screen watching was enabled but this machine has no desktop (headless). "
                    + "File watching continues; screen advice is off.");
            return;
        }
        activity = "watching";
        watcher.publish("screen", "Hey, I am watching your screen now — code away, I will speak up when I spot something. "
                + "Pair-programming mode, local only, nothing is uploaded. "
                + "Capturing every " + properties.screen().intervalSeconds() + "s; advice by "
                + (properties.screen().aiEnabled()
                        ? "local AI (" + properties.ollama().model() + ") with rule fallback"
                        : "rule engine (AI disabled)")
                + ". Pause it any time from the panel.");
        scheduler.scheduleWithFixedDelay(this::captureAndAdvise,
                3, properties.screen().intervalSeconds(), TimeUnit.SECONDS);
    }

    @PreDestroy
    void stop() {
        scheduler.shutdownNow();
    }

    public void pause() {
        paused = true;
        activity = "paused";
        watcher.publish("screen", "Screen watching paused. I will not look at your screen until you resume.");
    }

    public void resume() {
        paused = false;
        activity = "watching";
        previousOcr = "";
        gate.reset();
        watcher.publish("screen", "Screen watching resumed.");
    }

    public boolean isPaused() {
        return paused;
    }

    public boolean isEnabled() {
        return properties.screen().enabled() && !GraphicsEnvironment.isHeadless();
    }

    public Status status() {
        return new Status(
                properties.screen().enabled(),
                isEnabled(),
                paused,
                properties.screen().intervalSeconds(),
                properties.screen().cooldownSeconds(),
                properties.screen().aiEnabled() && properties.ollama().enabled(),
                properties.ollama().model(),
                lastCaptureAt,
                lastAnalysisAt,
                lastSource,
                lastError,
                paused ? "paused" : activity);
    }

    /**
     * One capture → OCR → diff → advise cycle. Package-visible logic for the
     * text half lives in {@link #adviseOnOcrText(String)} so it can be driven
     * with simulated OCR in tests; real capture needs a desktop.
     */
    private void captureAndAdvise() {
        if (paused) return;
        File shot = null;
        try {
            BufferedImage image = captureDesktop();
            lastCaptureAt = Instant.now();
            shot = Files.createTempFile("companion-screen-", ".png").toFile();
            ImageIO.write(image, "png", shot);
            String text = ocr(shot);
            if (text == null) {
                lastError = "Tesseract OCR not available (looked for '" + properties.screen().tesseractPath()
                        + "'). Install Tesseract or set --companion.screen.tesseract-path=...; "
                        + "screen advice is off until then — I will not guess at your screen.";
                activity = "alert";
                if (!ocrWarningPublished) {
                    ocrWarningPublished = true;
                    watcher.publish("screen", lastError);
                }
                return;
            }
            ocrWarningPublished = false;
            lastError = null;
            adviseOnOcrText(text);
        } catch (Exception e) {
            lastError = "Screen capture failed: " + e.getMessage();
            log.debug("Screen capture failed: {}", e.getMessage());
        } finally {
            if (shot != null) {
                // The screenshot is deleted after analysis, always.
                try {
                    Files.deleteIfExists(shot.toPath());
                } catch (Exception ignored) {
                    shot.deleteOnExit();
                }
            }
        }
    }

    /**
     * The text half of the flow: diff against the previous snapshot, and if
     * something relevant just appeared and the gate allows it, publish one
     * proactive advice card (AI first, rules fallback, source declared).
     */
    void adviseOnOcrText(String ocrText) {
        lastAnalysisAt = Instant.now();
        ScreenChangeDetector.Change change = ScreenChangeDetector.diff(previousOcr, ocrText);
        previousOcr = ocrText == null ? "" : ocrText;
        if (!change.hasRelevantChange()) return;
        if (!gate.tryAcquire(change.fingerprint(), Instant.now())) {
            log.debug("Screen change suppressed by cooldown/gap gate: {}", change.fingerprint());
            return;
        }
        List<ScreenTextAnalyzer.Advice> ruleAdvice = ScreenTextAnalyzer.analyze(ocrText);
        activity = "thinking";
        AdvisorService.Answer answer;
        try {
            answer = advisor.adviseOnScreen(change.relevantText(MAX_RELEVANT_CHARS), ruleAdvice);
        } finally {
            activity = "watching";
        }
        activity = answer.mood() == null ? "watching" : answer.mood();
        lastSource = answer.fromAi() ? "AI · " + properties.ollama().model() : "rules (Ollama not reachable)";
        String header = answer.fromAi()
                ? "[AI · " + properties.ollama().model() + "] "
                : "[Rules — Ollama not reachable] ";
        watcher.publish("screen-advice", header + answer.text(), answer.mood(), answer.searchQuery());
    }

    /** Capture the whole virtual desktop (all monitors) with Robot. */
    private BufferedImage captureDesktop() throws Exception {
        Rectangle bounds = new Rectangle();
        for (var device : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
            bounds = bounds.union(device.getDefaultConfiguration().getBounds());
        }
        return new Robot().createScreenCapture(bounds);
    }

    /** Local OCR via the tesseract CLI; null when unavailable or failing. */
    private String ocr(File image) {
        try {
            Process process = new ProcessBuilder(properties.screen().tesseractPath(),
                    image.getAbsolutePath(), "stdout", "--psm", "6")
                    .redirectErrorStream(true)
                    .start();
            String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!process.waitFor(30, TimeUnit.SECONDS) || process.exitValue() != 0) return null;
            return out;
        } catch (Exception e) {
            return null;
        }
    }
}
