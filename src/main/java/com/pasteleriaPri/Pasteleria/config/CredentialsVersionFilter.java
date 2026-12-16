package com.pasteleriaPri.Pasteleria.config;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.service.IClientService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Objects;

/**
 * Signs out a session opened before the account's password changed (spec 010, RF-16):
 * the request goes on as a guest.
 * Created with {@code new} in SecurityConfig, so it is not also registered as a servlet filter.
 */
public class CredentialsVersionFilter extends OncePerRequestFilter {

    private static final PathPatternRequestMatcher.Builder PATHS = PathPatternRequestMatcher.withDefaults();
    // Public files: not worth a database query each.
    private static final RequestMatcher STATIC_FILES = new OrRequestMatcher(
            PATHS.matcher("/css/**"), PATHS.matcher("/js/**"), PATHS.matcher("/images/**"),
            PATHS.matcher("/uploads/**"), PATHS.matcher("/favicon.ico"));

    private final IClientService clientService;
    private final SecurityContextLogoutHandler logoutHandler = new SecurityContextLogoutHandler();

    public CredentialsVersionFilter(IClientService clientService) {
        this.clientService = clientService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return STATIC_FILES.matches(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof ClientDTO client && isStale(client)) {
            // Invalidates the session and clears the context.
            logoutHandler.logout(request, response, authentication);
        }
        chain.doFilter(request, response);
    }

    // A deleted account has no version to compare with: its session is left alone.
    private boolean isStale(ClientDTO client) {
        int signedInWith = Objects.requireNonNullElse(client.getCredentialsVersionDTO(), 0);
        return clientService.findCredentialsVersion(client.getIdClientDTO())
                .filter(current -> current != signedInWith)
                .isPresent();
    }
}
