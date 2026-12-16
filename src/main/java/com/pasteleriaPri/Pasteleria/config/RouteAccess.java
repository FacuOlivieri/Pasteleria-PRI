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

    public enum Level { PUBLIC, AUTHENTICATED, CLIENT_OR_ADMIN, ADMIN }

    private record Rule(RequestMatcher matcher, Level level) {
    }

    private static final String ADMIN_AUTHORITY = "ROLE_ADMIN";
    private static final String CLIENT_AUTHORITY = "ROLE_CLIENT";

    private static final String API = "/api/pasteleria";
    private static final List<HttpMethod> WRITES =
            List.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE);

    private static final PathPatternRequestMatcher.Builder PATHS = PathPatternRequestMatcher.withDefaults();

    // Rules are in the same order as the route matrix of spec 002 (plan.md).
    private static final List<Rule> RULES = List.of(
            // REST API matrix (spec 004, plan.md rows 1-14). Ownership (own client/order) is decided
            // in the controllers. HEAD follows its GET; OPTIONS and unlisted API routes fall to AUTHENTICATED.
            any(Level.ADMIN, "/pasteleria/admin/**", API + "/admin/**"),
            any(Level.PUBLIC, API + "/cart/**"),
            // Writes are public too on purpose: they must reach the 405, not a role denial (CSRF is checked first).
            on(HttpMethod.GET, Level.PUBLIC, API + "/csrf"),
            writes(Level.PUBLIC, API + "/csrf"),
            on(HttpMethod.GET, Level.PUBLIC, API + "/product", API + "/product/{id}", API + "/product/type/{id}",
                    API + "/product/price", API + "/productType", API + "/productType/{id}",
                    API + "/productBox", API + "/productBox/{id}", API + "/productBox/type/{boxType}",
                    API + "/productBox/size/{boxSize}"),
            on(HttpMethod.POST, Level.PUBLIC, API + "/client/create", API + "/order/create"),
            writes(Level.ADMIN, API + "/product/**", API + "/productType/**", API + "/productBox/**"),
            on(HttpMethod.GET, Level.ADMIN, API + "/order", API + "/client"),
            on(HttpMethod.GET, Level.CLIENT_OR_ADMIN, API + "/order/{id}", API + "/order/client/{clientId}",
                    API + "/client/{id}"),
            on(HttpMethod.PUT, Level.CLIENT_OR_ADMIN, API + "/client/{id}"),
            on(HttpMethod.DELETE, Level.ADMIN, API + "/order/{id}", API + "/client/{id}"),
            on(HttpMethod.PATCH, Level.ADMIN, API + "/order/{id}/state"),
            on(HttpMethod.GET, Level.PUBLIC, "/", "/pasteleria", "/pasteleria/product", "/pasteleria/product/**",
                    "/pasteleria/client/new", "/pasteleria/login", "/pasteleria/password/forgot",
                    "/pasteleria/password/reset"),
            on(HttpMethod.POST, Level.PUBLIC, "/pasteleria/contact", "/pasteleria/client", "/pasteleria/login",
                    "/pasteleria/password/forgot", "/pasteleria/password/reset"),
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
            case CLIENT_OR_ADMIN -> trustResolver.isAuthenticated(authentication)
                    && (hasAuthority(authentication, CLIENT_AUTHORITY) || hasAuthority(authentication, ADMIN_AUTHORITY));
            case ADMIN -> trustResolver.isAuthenticated(authentication)
                    && hasAuthority(authentication, ADMIN_AUTHORITY);
        };
    }

    @Override
    public AuthorizationResult authorize(Supplier<? extends Authentication> authentication,
                                         RequestAuthorizationContext context) {
        return new AuthorizationDecision(isGranted(context.getRequest(), authentication.get()));
    }

    private static boolean hasAuthority(Authentication authentication, String authority) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(authority::equals);
    }

    // POST, PUT, PATCH and DELETE on the patterns (HEAD/OPTIONS are not writes).
    private static Rule writes(Level level, String... patterns) {
        List<RequestMatcher> matchers = WRITES.stream().map(m -> anyOf(patterns, m)).toList();
        return new Rule(request -> matchers.stream().anyMatch(m -> m.matches(request)), level);
    }

    private static Rule any(Level level, String... patterns) {
        return new Rule(anyOf(patterns, null), level);
    }

    // Spring MVC serves HEAD with the GET handler, so a GET rule must cover HEAD too.
    private static Rule on(HttpMethod method, Level level, String... patterns) {
        RequestMatcher matcher = anyOf(patterns, method);
        if (method != HttpMethod.GET) {
            return new Rule(matcher, level);
        }
        RequestMatcher head = anyOf(patterns, HttpMethod.HEAD);
        return new Rule(request -> matcher.matches(request) || head.matches(request), level);
    }

    private static RequestMatcher anyOf(String[] patterns, HttpMethod method) {
        List<PathPatternRequestMatcher> matchers = Arrays.stream(patterns)
                .map(p -> method == null ? PATHS.matcher(p) : PATHS.matcher(method, p))
                .toList();
        return request -> matchers.stream().anyMatch(m -> m.matches(request));
    }
}
