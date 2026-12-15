package com.pasteleriaPri.Pasteleria.config;

import com.pasteleriaPri.Pasteleria.dto.ApiErrorDTO;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Writes the single API error body straight to the response, for code that runs outside MVC handlers. */
@Component
public class ApiErrorWriter {

    @Autowired
    private ObjectMapper objectMapper;

    public void write(HttpServletResponse response, ApiErrorDTO error) throws IOException {
        response.setStatus(error.getStatus());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        // JSON is UTF-8 by definition: write bytes so no charset parameter is appended to the type.
        response.getOutputStream().write(objectMapper.writeValueAsString(error).getBytes(StandardCharsets.UTF_8));
    }
}
