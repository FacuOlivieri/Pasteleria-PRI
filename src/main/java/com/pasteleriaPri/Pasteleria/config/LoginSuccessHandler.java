package com.pasteleriaPri.Pasteleria.config;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.helpers.LoginOrigin;
import com.pasteleriaPri.Pasteleria.service.IClientService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** After a successful login, go to the validated origin or to the home page. */
@Component
public class LoginSuccessHandler implements AuthenticationSuccessHandler {

    @Autowired
    private IClientService clientService;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        // TEMPORARY BRIDGE (spec 002, removed in T7): the panel, header and checkout still
        // read the logged client from ClientService until they use the principal.
        clientService.recordLogin((ClientDTO) authentication.getPrincipal());
        response.sendRedirect(request.getContextPath()
                + LoginOrigin.targetOrHome(request.getParameter("origin")));
    }
}
