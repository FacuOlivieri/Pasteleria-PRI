package com.pasteleriaPri.Pasteleria.exception;

/**
 * Thrown when an order request cannot be turned into an order: no lines at all,
 * or a line whose quantity is missing or not a positive number.
 *
 * Extends RuntimeException, not NullPointerException - same reasoning as
 * InvalidClientDataException in this package. Note that NotFoundException here
 * does extend NullPointerException, so a catch of RuntimeException will pick
 * this one up but not that one.
 */
public class InvalidOrderDataException extends RuntimeException {
    public InvalidOrderDataException(String message) {
        super(message);
    }
}
