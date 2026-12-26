package com.arengineering.migrationcompanion.web;

import com.arengineering.migrationcompanion.advisor.AdvisorService;
import com.arengineering.migrationcompanion.rules.Checklist;
import com.arengineering.migrationcompanion.rules.Finding;
import com.arengineering.migrationcompanion.watch.CompanionEvent;
import com.arengineering.migrationcompanion.watch.ProjectWatcher;
import com.arengineering.migrationcompanion.screen.ScreenMonitor;
import com.arengineering.migrationcompanion.watch.ValidationService;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class CompanionController {

    private final ProjectWatcher watcher;
    private final AdvisorService advisor;
    private final ValidationService validation;
    private final ScreenMonitor screen;

    public CompanionController(ProjectWatcher watcher, AdvisorService advisor, ValidationService validation, ScreenMonitor screen) {
        this.watcher = watcher;
        this.advisor = advisor;
        this.validation = validation;
        this.screen = screen;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of(
                "projectDir", watcher.projectDir() == null ? "" : watcher.projectDir().toString(),
                "projectScanEnabled", watcher.projectScanEnabled(),
                "openFindings", watcher.findings().size(),
                "blockers", watcher.checklist().blockers(),
                "screenEnabled", screen.isEnabled(),
                "screenPaused", screen.isPaused(),
                "screen", screen.status(),
                "migrationPath", watcher.migrationPath());
    }

    /** Live screen-watching state for the panel (polled every few seconds). */
    @GetMapping("/screen/status")
    public ScreenMonitor.Status screenStatus() {
        return screen.status();
    }

    @GetMapping("/findings")
    public List<Finding> findings() {
        return watcher.findings();
    }

    @GetMapping("/checklist")
    public Checklist checklist() {
        return watcher.checklist();
    }

    /** Live feed for the side panel (Server-Sent Events). */
    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<CompanionEvent>> events() {
        return watcher.events()
                .map(e -> ServerSentEvent.<CompanionEvent>builder().event(e.type()).data(e).build());
    }

    public record ChatRequest(String question) {
    }

    @PostMapping("/chat")
    public Mono<AdvisorService.Answer> chat(@RequestBody ChatRequest request) {
        return Mono.fromCallable(() -> advisor.ask(request.question()))
                .subscribeOn(Schedulers.boundedElastic());
    }

    @PostMapping("/screen/pause")
    public ScreenMonitor.Status pauseScreen() {
        screen.pause();
        return screen.status();
    }

    @PostMapping("/screen/resume")
    public ScreenMonitor.Status resumeScreen() {
        screen.resume();
        return screen.status();
    }

    @PostMapping("/validate")
    public Mono<Map<String, String>> validate() {
        return Mono.fromFuture(validation.validate())
                .map(result -> Map.of("result", result));
    }
}
