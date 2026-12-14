package com.pasteleriaPri.Pasteleria.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Someone already signed in never sees or submits the login form: any GET or POST of the
 * login route is answered with a redirect home, before the CSRF and login filters run,
 * so the submission is not processed and the account is not switched (RF-14).
 * Created with {@code new} in SecurityConfig, so it is not also registered as a servlet filter.
 */
public class AuthenticatedLoginRedirectFilter extends OncePerRequestFilter {

    private static final String LOGIN_URL = "/pasteleria/login";
    private static final String HOME_URL = "/pasteleria";

    private final AuthenticationTrustResolver trustResolver = new AuthenticationTrustResolverImpl();

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !path.equals(LOGIN_URL) || !trustResolver.isAuthenticated(
                SecurityContextHolder.getContext().getAuthentication());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        response.sendRedirect(request.getContextPath() + HOME_URL);
    }
}
