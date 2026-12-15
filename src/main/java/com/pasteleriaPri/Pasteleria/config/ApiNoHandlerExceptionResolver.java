package com.pasteleriaPri.Pasteleria.config;

import com.pasteleriaPri.Pasteleria.helpers.ApiErrorMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.ErrorResponse;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

import java.io.IOException;

/**
 * Renders the API error body for failures that happen before a controller is chosen
 * (405, 415, unknown route), which the scoped {@code @RestControllerAdvice} never sees.
 * Acts only on {@code /api/} paths with no {@link HandlerMethod}; the web keeps its own handling.
 */
@Component
public class ApiNoHandlerExceptionResolver implements HandlerExceptionResolver, Ordered {

    private static final Logger log = LoggerFactory.getLogger(ApiNoHandlerExceptionResolver.class);
    private static final String API_PREFIX = "/api/";

    @Autowired
    private ApiErrorWriter writer;

    @Override
    public ModelAndView resolveException(HttpServletRequest request, HttpServletResponse response,
                                         Object handler, Exception ex) {
        if (handler instanceof HandlerMethod || !request.getRequestURI().startsWith(API_PREFIX)) {
            return null;
        }
        try {
            if (ex instanceof ErrorResponse errorResponse) {
                // Keeps headers such as Allow on a 405.
                errorResponse.getHeaders().forEach((name, values) -> values.forEach(v -> response.addHeader(name, v)));
            }
            writer.write(response, ApiErrorMapper.map(ex, request.getRequestURI()));
            return new ModelAndView();
        } catch (IOException ioe) {
            log.warn("Could not write the API error body for {}", request.getRequestURI(), ioe);
            return null;
        }
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
