package com.pasteleriaPri.Pasteleria.config;

import com.pasteleriaPri.Pasteleria.dto.LoginFormDTO;
import com.pasteleriaPri.Pasteleria.helpers.LoginOrigin;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.util.Map;

/**
 * One message for every failure (wrong password, unknown email, blanks, too long) so
 * the form never reveals which addresses are registered. The email goes back so it is
 * not retyped; the password never does.
 */
@Component
public class LoginFailureHandler implements AuthenticationFailureHandler {

    static final String LOGIN_ERROR = "El email o la contraseña no son correctos.";

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        LoginFormDTO form = LoginFormDTO.builder().emailDTO(request.getParameter("emailDTO")).build();
        SecurityFlash.redirect(request, response, loginUrl(request.getParameter("origin")),
                Map.of("loginError", LOGIN_ERROR, "loginFormDTO", form));
    }

    private static String loginUrl(String rawOrigin) {
        UriComponentsBuilder url = UriComponentsBuilder.fromPath("/pasteleria/login");
        LoginOrigin.sanitize(rawOrigin).ifPresent(origin -> url.queryParam("origin", origin));
        return url.build().encode().toUriString();
    }
}
