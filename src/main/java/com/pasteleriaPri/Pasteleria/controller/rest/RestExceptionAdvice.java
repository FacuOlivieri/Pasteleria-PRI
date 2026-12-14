package com.pasteleriaPri.Pasteleria.controller.rest;

import com.pasteleriaPri.Pasteleria.dto.ApiErrorDTO;
import com.pasteleriaPri.Pasteleria.helpers.ApiErrorMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.annotation.RestController;

/**
 * Turns every exception raised inside a REST controller into the single error body.
 * Scoped to {@code @RestController} so the web pages keep their own error handling.
 */
@RestControllerAdvice(annotations = RestController.class)
public class RestExceptionAdvice {

    private static final Logger log = LoggerFactory.getLogger(RestExceptionAdvice.class);

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorDTO> handle(Exception e, HttpServletRequest request) {
        ApiErrorDTO error = ApiErrorMapper.map(e, request.getRequestURI());
        if (error.getStatus() == HttpStatus.INTERNAL_SERVER_ERROR.value()) {
            // The stack trace goes to the log only, never to the response body.
            log.error("Unexpected error on {}", error.getPath(), e);
        }
        return ResponseEntity.status(error.getStatus()).contentType(MediaType.APPLICATION_JSON).body(error);
    }
}
