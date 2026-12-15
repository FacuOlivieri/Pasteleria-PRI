package com.pasteleriaPri.Pasteleria.controller.rest;

import com.pasteleriaPri.Pasteleria.dto.CsrfTokenDTO;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Hands the current CSRF token to API clients (RF-24). Errors go through RestExceptionAdvice. */
@RestController
@RequestMapping("/api/pasteleria/csrf")
public class CsrfRestController {

    @GetMapping
    public ResponseEntity<CsrfTokenDTO> token(CsrfToken csrfToken) {
        CsrfTokenDTO body = CsrfTokenDTO.builder()
                .token(csrfToken.getToken())
                .headerName(csrfToken.getHeaderName())
                .build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
