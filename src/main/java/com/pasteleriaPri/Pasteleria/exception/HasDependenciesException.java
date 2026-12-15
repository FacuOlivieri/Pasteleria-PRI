package com.pasteleriaPri.Pasteleria.exception;

/**
 * Thrown when a delete is refused because other records still depend on the resource.
 * Extends RuntimeException, not NullPointerException - see DuplicateEmailException for why that matters.
 */
public class HasDependenciesException extends RuntimeException {
    public HasDependenciesException(String message) {
        super(message);
    }
}
