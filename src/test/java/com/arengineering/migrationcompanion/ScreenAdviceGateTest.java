package com.arengineering.migrationcompanion;

import com.arengineering.migrationcompanion.screen.ScreenAdviceGate;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class ScreenAdviceGateTest {

    private static final Instant T0 = Instant.parse("2026-12-24T10:00:00Z");

    @Test
    void sameSituationIsNotRepeatedWithinCooldown() {
        var gate = new ScreenAdviceGate(Duration.ofSeconds(120), Duration.ofSeconds(20));
        assertTrue(gate.tryAcquire("abc", T0));
        assertFalse(gate.tryAcquire("abc", T0.plusSeconds(30)));
        assertFalse(gate.tryAcquire("abc", T0.plusSeconds(119)));
    }

    @Test
    void sameSituationIsAdvisedAgainAfterCooldown() {
        var gate = new ScreenAdviceGate(Duration.ofSeconds(120), Duration.ofSeconds(20));
        assertTrue(gate.tryAcquire("abc", T0));
        assertTrue(gate.tryAcquire("abc", T0.plusSeconds(121)));
    }

    @Test
    void differentSituationsStillRespectMinimumGap() {
        var gate = new ScreenAdviceGate(Duration.ofSeconds(120), Duration.ofSeconds(20));
        assertTrue(gate.tryAcquire("abc", T0));
        assertFalse(gate.tryAcquire("xyz", T0.plusSeconds(5)), "typing burst must not flood the panel");
        assertTrue(gate.tryAcquire("xyz", T0.plusSeconds(21)));
    }

    @Test
    void emptyFingerprintNeverAdvises() {
        var gate = new ScreenAdviceGate(Duration.ofSeconds(120), Duration.ofSeconds(20));
        assertFalse(gate.tryAcquire("none", T0));
        assertFalse(gate.tryAcquire("", T0));
        assertFalse(gate.tryAcquire(null, T0));
    }

    @Test
    void resetAllowsImmediateAdviceAgain() {
        var gate = new ScreenAdviceGate(Duration.ofSeconds(120), Duration.ofSeconds(20));
        assertTrue(gate.tryAcquire("abc", T0));
        gate.reset();
        assertTrue(gate.tryAcquire("abc", T0.plusSeconds(1)));
    }
}
