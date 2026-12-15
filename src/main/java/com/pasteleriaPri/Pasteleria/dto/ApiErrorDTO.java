package com.pasteleriaPri.Pasteleria.dto;

import lombok.Builder;
import lombok.Data;

/**
 * Single error body of the REST API. Field names have no "DTO" suffix on purpose:
 * they are a public contract (spec 004, RF-20).
 */
@Data
@Builder
public class ApiErrorDTO {
    private int status;
    private String error;
    private String message;
    private String path;
}
