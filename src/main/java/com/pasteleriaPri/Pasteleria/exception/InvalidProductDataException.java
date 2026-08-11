package com.pasteleriaPri.Pasteleria.exception;

/**
 * Thrown when a product upload cannot be accepted - today only for an image file
 * that fails validateImageFile (wrong content type/extension).
 *
 * Extends RuntimeException, not NullPointerException - same reasoning as
 * InvalidClientDataException/InvalidOrderDataException in this package.
 */
public class InvalidProductDataException extends RuntimeException {
    public InvalidProductDataException(String message) {
        super(message);
    }
}
