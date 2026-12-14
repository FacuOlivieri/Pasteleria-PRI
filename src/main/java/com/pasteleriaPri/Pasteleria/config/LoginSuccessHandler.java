package com.pasteleriaPri.Pasteleria.config;

import com.pasteleriaPri.Pasteleria.helpers.LoginOrigin;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** After a successful login, go to the validated origin or to the home page. */
@Component
public class LoginSuccessHandler implements AuthenticationSuccessHandler {

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        response.sendRedirect(request.getContextPath()
                + LoginOrigin.targetOrHome(request.getParameter("origin")));
    }
}
