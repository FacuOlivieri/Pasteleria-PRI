package com.pasteleriaPri.Pasteleria.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.AuthorizationResult;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

/**
 * The ONLY place that decides who may open what. Ordered rules, first match wins;
 * anything not listed is AUTHENTICATED (closed by default), so a new route is
 * protected until someone lists it here on purpose.
 *
 * The lists are exact on purpose: a blanket "/pasteleria/**" public rule is what
 * would leave future routes open.
 */
@Component
public class RouteAccess implements AuthorizationManager<RequestAuthorizationContext> {

    public enum Level { PUBLIC, AUTHENTICATED, ADMIN }

    private record Rule(RequestMatcher matcher, Level level) {
    }

    private static final String ADMIN_AUTHORITY = "ROLE_ADMIN";

    private static final PathPatternRequestMatcher.Builder PATHS = PathPatternRequestMatcher.withDefaults();

    // Rules are in the same order as the route matrix of spec 002 (plan.md).
    private static final List<Rule> RULES = List.of(
            any(Level.ADMIN, "/pasteleria/admin/**", "/api/pasteleria/admin/**"),
            // The rest of the REST API stays open until spec 003 (RF-27); the cart API is public too.
            any(Level.PUBLIC, "/api/pasteleria/**"),
            on(HttpMethod.GET, Level.PUBLIC, "/", "/pasteleria", "/pasteleria/product", "/pasteleria/product/**",
                    "/pasteleria/client/new", "/pasteleria/login"),
            on(HttpMethod.POST, Level.PUBLIC, "/pasteleria/contact", "/pasteleria/client", "/pasteleria/login"),
            any(Level.PUBLIC, "/pasteleria/cart", "/pasteleria/cart/**",
                    "/pasteleria/checkout", "/pasteleria/checkout/**", "/pasteleria/logout"),
            any(Level.PUBLIC, "/css/**", "/js/**", "/images/**", "/uploads/**", "/error", "/favicon.ico",
                    // Public so a guest denied by CSRF sees the message instead of the login; the
                    // forward after an access denial is authorized again (all dispatcher types).
                    "/pasteleria/error/forbidden"));

    private final AuthenticationTrustResolver trustResolver = new AuthenticationTrustResolverImpl();

    public Level levelFor(HttpServletRequest request) {
        return RULES.stream()
                .filter(rule -> rule.matcher().matches(request))
                .map(Rule::level)
                .findFirst()
                .orElse(Level.AUTHENTICATED);
    }

    public boolean isGranted(HttpServletRequest request, Authentication authentication) {
        return switch (levelFor(request)) {
            case PUBLIC -> true;
            case AUTHENTICATED -> trustResolver.isAuthenticated(authentication);
            case ADMIN -> trustResolver.isAuthenticated(authentication) && hasAuthority(authentication);
        };
    }

    @Override
    public AuthorizationResult authorize(Supplier<? extends Authentication> authentication,
                                         RequestAuthorizationContext context) {
        return new AuthorizationDecision(isGranted(context.getRequest(), authentication.get()));
    }

    private static boolean hasAuthority(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(ADMIN_AUTHORITY::equals);
    }

    private static Rule any(Level level, String... patterns) {
        return new Rule(anyOf(patterns, null), level);
    }

    private static Rule on(HttpMethod method, Level level, String... patterns) {
        return new Rule(anyOf(patterns, method), level);
    }

    private static RequestMatcher anyOf(String[] patterns, HttpMethod method) {
        List<PathPatternRequestMatcher> matchers = Arrays.stream(patterns)
                .map(p -> method == null ? PATHS.matcher(p) : PATHS.matcher(method, p))
                .toList();
        return request -> matchers.stream().anyMatch(m -> m.matches(request));
    }
}
