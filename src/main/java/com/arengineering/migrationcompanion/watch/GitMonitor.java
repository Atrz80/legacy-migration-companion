package com.arengineering.migrationcompanion.watch;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Watches `git diff` in the project (if it is a repo) and advises on the
 * change as a whole, not just file by file: big-bang diffs, config-only
 * changes without tests, and good checkpoints to commit.
 */
@Service
public class GitMonitor {

    private final ProjectWatcher watcher;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "companion-git");
        t.setDaemon(true);
        return t;
    });
    private String lastDiffHash = "";
    private boolean repoChecked;
    private boolean isRepo;

    public GitMonitor(ProjectWatcher watcher) {
        this.watcher = watcher;
    }

    @PostConstruct
    void start() {
        scheduler.scheduleWithFixedDelay(this::check, 10, 30, TimeUnit.SECONDS);
    }

    @PreDestroy
    void stop() {
        scheduler.shutdownNow();
    }

    void check() {
        if (!watcher.projectScanEnabled()) return; // screen-only: no local repo to watch
        try {
            if (!repoChecked) {
                repoChecked = true;
                isRepo = runGit("rev-parse", "--is-inside-work-tree") != null;
                if (isRepo) watcher.publish("git", "Git repo detected - I will also watch your diff and advise on it.");
            }
            if (!isRepo) return;
            String stat = runGit("diff", "--stat");
            if (stat == null) return;
            String hash = Integer.toHexString(stat.hashCode());
            if (hash.equals(lastDiffHash)) return; // nothing new: do not spam
            lastDiffHash = hash;
            adviseOnDiff(stat);
        } catch (Exception ignored) {
            // git missing or repo oddity: file watching still covers the basics
        }
    }

    void adviseOnDiff(String diffStat) {
        if (diffStat.isBlank()) return;
        long files = diffStat.lines().filter(l -> l.contains("|")).count();
        boolean touchesTests = diffStat.contains("src/test");
        boolean touchesConfig = diffStat.contains(".yml") || diffStat.contains(".properties") || diffStat.contains("pom.xml");
        if (files >= 25) {
            watcher.publish("git", "Your diff already touches " + files + " files. In a migration, "
                    + "commit a green checkpoint now - giant uncommitted diffs are where rollbacks go to die.");
        } else if (touchesConfig && !touchesTests && files >= 3) {
            watcher.publish("git", "Config/build files changed but no tests touched yet. "
                    + "Renamed properties fail silently - run the context test before going further.");
        } else if (files > 0) {
            watcher.publish("git", "Diff so far: " + files + " file(s) changed. Keep steps small and green.");
        }
    }

    private String runGit(String... args) {
        try {
            String[] command = new String[args.length + 1];
            command[0] = "git";
            System.arraycopy(args, 0, command, 1, args.length);
            Process process = new ProcessBuilder(command)
                    .directory(watcher.projectDir().toFile())
                    .redirectErrorStream(true)
                    .start();
            String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!process.waitFor(15, TimeUnit.SECONDS) || process.exitValue() != 0) return null;
            return out;
        } catch (Exception e) {
            return null;
        }
    }
}
