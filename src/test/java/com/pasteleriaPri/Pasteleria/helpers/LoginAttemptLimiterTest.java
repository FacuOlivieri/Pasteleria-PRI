package com.pasteleriaPri.Pasteleria.helpers;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginAttemptLimiterTest {

    private static final Instant START = Instant.parse("2026-01-01T10:00:00Z");

    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(2, Duration.ofMinutes(15));

    private void exhaust(String email) {
        assertTrue(limiter.tryAcquire(email, START));
        assertTrue(limiter.tryAcquire(email, START));
    }

    @Test
    void blocksAfterTheLimitWithoutAffectingOtherEmails() {
        exhaust("a@b.com");

        assertFalse(limiter.tryAcquire("a@b.com", START));
        assertTrue(limiter.tryAcquire("c@d.com", START));
    }

    @Test
    void unblocksWhenTheWindowEndsAndBlockedAttemptsDoNotExtendIt() {
        exhaust("a@b.com");

        assertFalse(limiter.tryAcquire("a@b.com", START.plus(Duration.ofMinutes(14))));
        assertTrue(limiter.tryAcquire("a@b.com", START.plus(Duration.ofMinutes(15))));
    }

    @Test
    void resetClearsTheCount() {
        exhaust("a@b.com");

        limiter.reset("a@b.com");

        assertTrue(limiter.tryAcquire("a@b.com", START));
    }

    @Test
    void caseSpacesAndAccentsShareOneCounter() {
        exhaust("admin@b.com");

        assertFalse(limiter.tryAcquire("  ADMÍN@B.com ", START));
    }
}
