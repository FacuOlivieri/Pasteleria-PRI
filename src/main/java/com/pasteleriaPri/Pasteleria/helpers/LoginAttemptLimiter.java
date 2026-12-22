package com.pasteleriaPri.Pasteleria.helpers;

import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * In-memory count of login attempts per email. After the limit, the email is rejected until
 * the window that began with its first attempt ends. A successful login clears it.
 */
// shortcut: resets on restart, counts per server and per email only (not per IP), so anyone can
// lock a known email out; add an IP limit or a shared store if any of that matters.
public class LoginAttemptLimiter {

    private static final int MAX_EMAIL_LENGTH = 254;

    private record Window(Instant end, int used) {
    }

    private final int limit;
    private final Duration window;
    private final Map<String, Window> windows = new HashMap<>();
    private Instant nextPurge = Instant.MIN;

    public LoginAttemptLimiter(int limit, Duration window) {
        this.limit = limit;
        this.window = window;
    }

    /** Counts the attempt before the password is checked, so parallel requests cannot exceed the limit. */
    public synchronized boolean tryAcquire(String email, Instant now) {
        purgeExpired(now);
        String key = key(email);
        Window current = windows.get(key);
        if (current == null || !now.isBefore(current.end())) {
            current = new Window(now.plus(window), 0);
        }
        if (current.used() >= limit) {
            return false;
        }
        windows.put(key, new Window(current.end(), current.used() + 1));
        return true;
    }

    public synchronized void reset(String email) {
        windows.remove(key(email));
    }

    // Once per window, so made-up emails do not pile up in memory.
    private void purgeExpired(Instant now) {
        if (now.isBefore(nextPurge)) {
            return;
        }
        windows.values().removeIf(w -> !now.isBefore(w.end()));
        nextPurge = now.plus(window);
    }

    // The database compares emails ignoring case, accents and trailing spaces; so must the count.
    private static String key(String email) {
        String plain = Normalizer.normalize(email, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .strip()
                .toLowerCase(Locale.ROOT);
        return plain.length() > MAX_EMAIL_LENGTH ? plain.substring(0, MAX_EMAIL_LENGTH) : plain;
    }
}
