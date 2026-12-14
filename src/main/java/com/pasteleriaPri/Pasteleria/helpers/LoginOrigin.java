package com.pasteleriaPri.Pasteleria.helpers;

import java.util.Arrays;
import java.util.Optional;

/**
 * Decides whether a post-login destination is a safe internal web path.
 * Only the path is accepted (no query string) and anything doubtful is rejected,
 * so the caller falls back to the home page instead of redirecting somewhere unsafe.
 */
public final class LoginOrigin {

    static final String HOME = "/pasteleria";
    private static final String PREFIX = HOME + "/";
    private static final String LOGIN = HOME + "/login";
    private static final String LOGOUT = HOME + "/logout";

    private LoginOrigin() {
    }

    public static Optional<String> sanitize(String raw) {
        if (raw == null || !raw.startsWith(PREFIX)) {
            return Optional.empty();
        }
        if (hasForbiddenCharacter(raw) || raw.contains("//") || hasDotSegment(raw)
                || isAuthPath(raw, LOGIN) || isAuthPath(raw, LOGOUT)) {
            return Optional.empty();
        }
        return Optional.of(raw);
    }

    public static String targetOrHome(String raw) {
        return sanitize(raw).orElse(HOME);
    }

    // '%' rejects every encoding (%2f, %5c, %0a, %2e%2e); ';' rejects path parameters.
    private static boolean hasForbiddenCharacter(String raw) {
        return raw.chars().anyMatch(c -> c < 0x20 || c == 0x7F || c == '\\' || c == '%' || c == ';');
    }

    private static boolean hasDotSegment(String raw) {
        return Arrays.stream(raw.split("/")).anyMatch(s -> s.equals(".") || s.equals(".."));
    }

    private static boolean isAuthPath(String raw, String authPath) {
        return raw.equals(authPath) || raw.startsWith(authPath + "/");
    }
}
