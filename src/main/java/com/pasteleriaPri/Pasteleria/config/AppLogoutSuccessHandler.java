package com.pasteleriaPri.Pasteleria.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Map;

/**
 * Always ends on the home page. The "signed out" message only appears when someone
 * was really signed in, so a guest or an expired session gets no message and no error.
 * Runs after the session was invalidated, so the flash lands in the new session.
 */
@Component
public class AppLogoutSuccessHandler implements LogoutSuccessHandler {

    static final String LOGGED_OUT = "Cerraste sesión.";

    @Override
    public void onLogoutSuccess(HttpServletRequest request, HttpServletResponse response,
                                Authentication authentication) throws IOException {
        Map<String, Object> flash = wasSignedIn(authentication)
                ? Map.of("pageMessage", LOGGED_OUT) : Map.of();
        SecurityFlash.redirect(request, response, "/pasteleria", flash);
    }

    private static boolean wasSignedIn(Authentication authentication) {
        return authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }
}
