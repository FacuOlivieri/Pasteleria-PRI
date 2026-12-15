package com.pasteleriaPri.Pasteleria.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Decides which requests must carry a CSRF token: every write of the web and of the REST API (RF-18, spec 004 RF-22).
 *
 * CsrfFilter runs BEFORE the authorization filter, so a plain "token required" rule would
 * answer a guest or a CLIENT with the CSRF error instead of the login redirect (RF-6) or
 * the role denial (RF-8). The last check asks RouteAccess whether the person would be let
 * in anyway; if not, no token is demanded and the permission flow gives the answer.
 */
@Component
public class CsrfRequiredMatcher implements RequestMatcher {

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    private static final PathPatternRequestMatcher.Builder PATHS = PathPatternRequestMatcher.withDefaults();
    private static final RequestMatcher LOGOUT = PATHS.matcher(HttpMethod.POST, "/pasteleria/logout");

    @Autowired
    private RouteAccess routeAccess;

    @Override
    public boolean matches(HttpServletRequest request) {
        if (SAFE_METHODS.contains(request.getMethod())) {
            return false;
        }
        // RF-17: logout works without token, also with an expired session.
        if (LOGOUT.matches(request)) {
            return false;
        }
        // RF-6, RF-8: denied requests flow on to the authorization filter instead.
        return routeAccess.isGranted(request, SecurityContextHolder.getContext().getAuthentication());
    }
}
