package com.pasteleriaPri.Pasteleria.config;

import com.pasteleriaPri.Pasteleria.helpers.ApiErrorMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** A guest asked for a protected API route: 401 in the single JSON error format, never a redirect. */
@Component
public class ApiAuthenticationEntryPoint implements AuthenticationEntryPoint {

    @Autowired
    private ApiErrorWriter writer;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        writer.write(response, ApiErrorMapper.map(authException, request.getRequestURI()));
    }
}
