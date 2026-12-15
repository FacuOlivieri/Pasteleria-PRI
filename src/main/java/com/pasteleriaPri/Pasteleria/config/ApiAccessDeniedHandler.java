package com.pasteleriaPri.Pasteleria.config;

import com.pasteleriaPri.Pasteleria.helpers.ApiErrorMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 403 of the API in the single JSON error format. A CSRF failure and a role denial get
 * different texts (the mapper tells them apart by exception type).
 */
@Component
public class ApiAccessDeniedHandler implements AccessDeniedHandler {

    @Autowired
    private ApiErrorWriter writer;

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        writer.write(response, ApiErrorMapper.map(accessDeniedException, request.getRequestURI()));
    }
}
