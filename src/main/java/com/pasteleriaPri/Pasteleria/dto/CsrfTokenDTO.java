package com.pasteleriaPri.Pasteleria.dto;

import lombok.Builder;
import lombok.Data;

/**
 * Body of the CSRF token endpoint (spec 004, RF-24). Field names have no "DTO" suffix on
 * purpose: they are a public contract. Nothing about the person may ever be added here.
 */
@Data
@Builder
public class CsrfTokenDTO {
    private String token;
    private String headerName;
}
