package com.pasteleriaPri.Pasteleria.config;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.service.IClientService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * The only thing standing between a visitor and the admin panel.
 *
 * It lives in one place on purpose. The alternative - a check at the top of every
 * admin controller method - works right up until someone adds the twelfth method
 * and forgets, and nothing fails loudly when they do. Here, a new admin route is
 * covered the moment its URL matches the pattern in WebMvcConfig.
 *
 * This is not Spring Security. There is none in this project, so this is a plain
 * session check: it answers "is the account on this session an ADMIN", nothing
 * more. It is not a substitute for real authentication if this ever ships.
 */
@Component
public class AdminInterceptor implements HandlerInterceptor {

    private static final String API_PREFIX = "/api/";

    @Autowired
    private IClientService clientService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        ClientDTO loggedClient = clientService.getLoggedClient();

        if (loggedClient != null && loggedClient.getRoleDTO() == ClientRole.ADMIN) {
            return true;
        }

        // The API answers with a status code; a browser gets sent somewhere it can
        // actually do something about it. Redirecting a fetch() would hand the JS
        // an HTML login page with a 200 on it, which is worse than a clean 403.
        if (request.getRequestURI().startsWith(API_PREFIX)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return false;
        }

        // Same answer whether nobody is signed in or a customer is: telling a
        // signed-in customer that the panel exists and they are merely not welcome
        // is information they have no use for.
        response.sendRedirect(request.getContextPath() + "/pasteleria");
        return false;
    }
}
