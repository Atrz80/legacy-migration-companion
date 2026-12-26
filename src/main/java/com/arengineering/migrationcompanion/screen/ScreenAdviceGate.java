package com.arengineering.migrationcompanion.screen;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Anti-spam gate for proactive screen advice.
 *
 * <p>A pair programmer who repeats the same warning every ten seconds gets
 * muted. Two rules:
 * <ul>
 *   <li><b>Per-situation cooldown</b> — the same fingerprint (same visible
 *       error/code) is advised on at most once per cooldown window. If the
 *       developer fixes it and it comes back later, it is advised again.</li>
 *   <li><b>Global minimum gap</b> — two advice cards never land closer than
 *       the configured gap, however different they are, so typing bursts do
 *       not flood the panel (or hammer the local LLM).</li>
 * </ul>
 * Time is passed in, so the gate is deterministic in tests.
 */
public final class ScreenAdviceGate {

    private final Duration cooldown;
    private final Duration minGap;
    private final Map<String, Instant> lastAdvisedByFingerprint = new ConcurrentHashMap<>();
    private volatile Instant lastAdviceAt;

    public ScreenAdviceGate(Duration cooldown, Duration minGap) {
        this.cooldown = cooldown == null ? Duration.ofMinutes(2) : cooldown;
        this.minGap = minGap == null ? Duration.ofSeconds(20) : minGap;
    }

    /**
     * Try to claim the right to advise on {@code fingerprint} at {@code now}.
     * Returns true (and records the claim) only if both rules allow it.
     */
    public synchronized boolean tryAcquire(String fingerprint, Instant now) {
        if (fingerprint == null || fingerprint.isBlank() || "none".equals(fingerprint)) return false;
        Instant lastForFingerprint = lastAdvisedByFingerprint.get(fingerprint);
        if (lastForFingerprint != null && now.isBefore(lastForFingerprint.plus(cooldown))) {
            return false;
        }
        if (lastAdviceAt != null && now.isBefore(lastAdviceAt.plus(minGap))) {
            return false;
        }
        lastAdvisedByFingerprint.put(fingerprint, now);
        lastAdviceAt = now;
        // Keep the map small: drop fingerprints whose cooldown has expired.
        lastAdvisedByFingerprint.entrySet().removeIf(
                e -> !e.getKey().equals(fingerprint) && now.isAfter(e.getValue().plus(cooldown)));
        return true;
    }

    /** Forget everything (e.g. on resume), so the current screen is advised afresh. */
    public synchronized void reset() {
        lastAdvisedByFingerprint.clear();
        lastAdviceAt = null;
    }
}
