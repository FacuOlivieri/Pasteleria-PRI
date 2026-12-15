package com.pasteleriaPri.Pasteleria.exception;

/**
 * Thrown by the REST controllers when the caller is authenticated (or a guest) but may not
 * touch the resource or act as the identity requested. Extends RuntimeException, not
 * NullPointerException - see DuplicateEmailException for why that matters.
 */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
