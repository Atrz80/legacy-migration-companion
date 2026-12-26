package com.arengineering.migrationcompanion.watch;

import com.arengineering.migrationcompanion.CompanionProperties;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/** Runs the configured build command in the watched project and reports to the feed. */
@Service
public class ValidationService {

    private final CompanionProperties properties;
    private final ProjectWatcher watcher;

    public ValidationService(CompanionProperties properties, ProjectWatcher watcher) {
        this.properties = properties;
        this.watcher = watcher;
    }

    public CompletableFuture<String> validate() {
        if (!watcher.projectScanEnabled()) {
            String msg = "No local project configured, so there is nothing to build here. "
                    + "Screen pair programming keeps working; run the build where your code lives "
                    + "(e.g. the Codespaces terminal) and I will advise on what appears on screen.";
            watcher.publish("validation", msg);
            return CompletableFuture.completedFuture(msg);
        }
        String command = properties.validationCommand();
        watcher.publish("validation", "Running validation: " + command);
        return CompletableFuture.supplyAsync(() -> {
            try {
                Process process = new ProcessBuilder(command.split("\\s+"))
                        .directory(watcher.projectDir().toFile())
                        .redirectErrorStream(true)
                        .start();
                String output;
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    output = reader.lines().collect(Collectors.joining("\n"));
                }
                boolean finished = process.waitFor(5, TimeUnit.MINUTES);
                if (!finished) {
                    process.destroyForcibly();
                    String msg = "Validation timed out after 5 minutes: " + command;
                    watcher.publish("validation", msg);
                    return msg;
                }
                int exit = process.exitValue();
                String tail = output.length() > 2000 ? output.substring(output.length() - 2000) : output;
                String msg = exit == 0
                        ? "Validation passed (" + command + "). Build is green; keep migrating."
                        : "Validation FAILED (exit " + exit + ", " + command + "). Last output:\n" + tail;
                watcher.publish("validation", msg);
                return msg;
            } catch (Exception e) {
                String msg = "Could not run validation '" + command + "': " + e.getMessage()
                        + ". Is Maven installed and on PATH? The companion keeps watching regardless.";
                watcher.publish("validation", msg);
                return msg;
            }
        });
    }
}
