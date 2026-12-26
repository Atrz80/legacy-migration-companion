package com.arengineering.migrationcompanion.watch;

import com.arengineering.migrationcompanion.CompanionProperties;
import com.arengineering.migrationcompanion.rules.Checklist;
import com.arengineering.migrationcompanion.rules.Finding;
import com.arengineering.migrationcompanion.rules.MigrationPath;
import com.arengineering.migrationcompanion.rules.RuleEngine;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

/**
 * OPTIONAL local project watching. The main mode is screen pair
 * programming (see ScreenMonitor): the code may live in GitHub Codespaces
 * or any remote IDE and never touch this disk. Only when a project-dir is
 * configured and exists does this watcher scan it and add findings as extra
 * context; without one it stays idle and never blocks startup or advice.
 */
@Service
public class ProjectWatcher {

    private static final Logger log = LoggerFactory.getLogger(ProjectWatcher.class);
    private static final Set<String> WATCHED = Set.of(".java", ".xml", ".gradle", ".yml", ".yaml", ".properties");

    private final Path projectDir; // null in screen-only mode
    private final boolean projectScanEnabled;
    private final RuleEngine engine;
    private final Sinks.Many<CompanionEvent> sink = Sinks.many().multicast().directBestEffort();
    private final Deque<CompanionEvent> history = new ConcurrentLinkedDeque<>();
    // Two threads: one blocks in WatchService.take(), the other debounces rescans.
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2, r -> {
        Thread t = new Thread(r, "companion-watcher");
        t.setDaemon(true);
        return t;
    });

    private volatile List<Finding> findings = List.of();
    private WatchService watchService;
    private ScheduledFuture<?> pendingRescan;

    private final CompanionProperties properties;

    public ProjectWatcher(CompanionProperties properties, RuleEngine engine) {
        this.properties = properties;
        Path configured = properties.projectDir();
        this.projectDir = configured == null ? null : configured.toAbsolutePath().normalize();
        this.projectScanEnabled = projectDir != null && Files.isDirectory(projectDir);
        this.engine = engine;
    }

    public String migrationPath() {
        return projectScanEnabled ? engine.path().describe() : "screen-only (no local project)";
    }

    /** False in screen-only mode (Codespaces / remote IDE / no project-dir). */
    public boolean projectScanEnabled() {
        return projectScanEnabled;
    }

    @PostConstruct
    void start() {
        if (!projectScanEnabled) {
            String why = projectDir == null
                    ? "no local project configured"
                    : "configured project-dir does not exist: " + projectDir;
            log.info("Screen-only mode ({}); local scan disabled, screen advice unaffected.", why);
            publish("scan", "Screen-only pair programming: " + why
                    + ". I watch your screen (Codespaces, remote IDE or local editor) and advise from what appears there.");
            return;
        }
        engine.setPath(MigrationPath.detect(projectDir, properties.target().boot(), properties.target().java()));
        findings = engine.scan(projectDir);
        publish("scan", "Watching " + projectDir + " (" + migrationPath() + "). Initial scan: " + findings.size()
                + " finding(s), " + Checklist.from(findings).blockers() + " blocker(s). "
                + Checklist.from(findings).nextStep());
        try {
            watchService = FileSystems.getDefault().newWatchService();
            registerAll(projectDir);
            scheduler.execute(this::watchLoop);
        } catch (IOException e) {
            log.warn("File watching unavailable ({}); panel still serves the initial scan.", e.getMessage());
            publish("warning", "File watching unavailable: " + e.getMessage());
        }
    }

    @PreDestroy
    void stop() throws IOException {
        scheduler.shutdownNow();
        if (watchService != null) watchService.close();
    }

    public List<Finding> findings() {
        return findings;
    }

    public Checklist checklist() {
        return Checklist.from(findings);
    }

    public Path projectDir() {
        return projectDir;
    }

    public Flux<CompanionEvent> events() {
        return Flux.concat(Flux.fromIterable(history), sink.asFlux());
    }

    public void publish(String type, String message) {
        publish(CompanionEvent.of(type, message));
    }

    /** Publish with an explicit avatar mood and optional "check online" query. */
    public void publish(String type, String message, String mood, String searchQuery) {
        publish(CompanionEvent.of(type, message, mood, searchQuery));
    }

    private void publish(CompanionEvent event) {
        history.addLast(event);
        while (history.size() > 200) history.pollFirst();
        sink.tryEmitNext(event);
    }

    private void watchLoop() {
        try {
            while (!Thread.currentThread().isInterrupted()) {
                WatchKey key = watchService.take();
                Set<String> changed = new TreeSet<>();
                for (WatchEvent<?> event : key.pollEvents()) {
                    if (event.context() instanceof Path name && isWatched(name.toString())) {
                        changed.add(name.toString());
                    }
                }
                key.reset();
                if (!changed.isEmpty()) scheduleRescan(changed);
            }
        } catch (InterruptedException | ClosedWatchServiceException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Debounce editor save bursts into one rescan. */
    private synchronized void scheduleRescan(Set<String> changed) {
        if (pendingRescan != null) pendingRescan.cancel(false);
        pendingRescan = scheduler.schedule(() -> rescan(changed), 600, TimeUnit.MILLISECONDS);
    }

    void rescan(Set<String> changedFiles) {
        if (!projectScanEnabled) return;
        engine.setPath(MigrationPath.detect(projectDir, properties.target().boot(), properties.target().java()));
        List<Finding> before = findings;
        List<Finding> after = engine.scan(projectDir);
        findings = after;

        Set<String> beforeKeys = before.stream().map(Finding::key).collect(Collectors.toSet());
        Set<String> afterKeys = after.stream().map(Finding::key).collect(Collectors.toSet());
        List<Finding> fixed = before.stream().filter(f -> !afterKeys.contains(f.key())).toList();
        List<Finding> introduced = after.stream().filter(f -> !beforeKeys.contains(f.key())).toList();

        publish("change", "Saw you change " + String.join(", ", changedFiles) + ". Rescanned: "
                + after.size() + " finding(s) open.");
        fixed.forEach(f -> publish("fixed", "Fixed: " + f.ruleId() + " in " + f.file() + ". Nice, that one is off the list."));
        introduced.forEach(f -> publish("new-finding", "Careful: new " + f.severity() + " in " + f.file()
                + ":" + f.line() + " - " + f.explanation() + " Do this: " + f.recommendedStep()));
        if (fixed.isEmpty() && introduced.isEmpty()) {
            publish("advice", "No findings changed. " + checklist().nextStep());
        } else {
            publish("advice", checklist().nextStep());
        }
    }

    private boolean isWatched(String name) {
        return name.equals("pom.xml") || name.equals("build.gradle") || name.equals("spring.factories")
                || WATCHED.stream().anyMatch(name::endsWith);
    }

    private void registerAll(Path root) throws IOException {
        if (!Files.isDirectory(root)) return;
        try (var walk = Files.walk(root)) {
            for (Path dir : walk.filter(Files::isDirectory).toList()) {
                String name = dir.getFileName() == null ? "" : dir.getFileName().toString();
                if (Set.of("target", "build", ".git", "node_modules").contains(name)) continue;
                dir.register(watchService,
                        StandardWatchEventKinds.ENTRY_CREATE,
                        StandardWatchEventKinds.ENTRY_MODIFY,
                        StandardWatchEventKinds.ENTRY_DELETE);
            }
        }
    }
}
