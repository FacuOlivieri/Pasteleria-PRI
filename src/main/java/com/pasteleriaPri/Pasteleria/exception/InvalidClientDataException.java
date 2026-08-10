package com.pasteleriaPri.Pasteleria.exception;

/**
 * Thrown when a client registration fails the manual checks in
 * {@code Validator.validateClientRegistration} (a required field is
 * blank, or the password fails the complexity rule). Extends
 * RuntimeException, not NullPointerException - see DuplicateEmailException
 * in this package for why that distinction matters here.
 */
public class InvalidClientDataException extends RuntimeException {
    public InvalidClientDataException(String message) {
        super(message);
    }
}
