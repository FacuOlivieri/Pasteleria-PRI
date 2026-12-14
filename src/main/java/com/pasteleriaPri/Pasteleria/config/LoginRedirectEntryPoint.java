package com.pasteleriaPri.Pasteleria.config;

import com.pasteleriaPri.Pasteleria.helpers.LoginOrigin;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpMethod;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * A guest asked for a protected web route: send them to the login form with a notice.
 * The requested route is remembered (as ?origin=) only for reads: a write is never
 * replayed after logging in.
 */
@Component
public class LoginRedirectEntryPoint implements AuthenticationEntryPoint {

    static final String NOTICE = "Inicia sesión para continuar.";
    private static final String LOGIN_URL = "/pasteleria/login";

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        SecurityFlash.redirect(request, response, LOGIN_URL + originQuery(request),
                Map.of("loginNotice", NOTICE));
    }

    private static String originQuery(HttpServletRequest request) {
        if (!isRead(request)) {
            return "";
        }
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return LoginOrigin.sanitize(path)
                .map(origin -> "?origin=" + URLEncoder.encode(origin, StandardCharsets.UTF_8))
                .orElse("");
    }

    private static boolean isRead(HttpServletRequest request) {
        return HttpMethod.GET.matches(request.getMethod()) || HttpMethod.HEAD.matches(request.getMethod());
    }
}
