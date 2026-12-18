package com.pasteleriaPri.Pasteleria.exception;

/** A product price that breaks one of the price rules; the message is shown to the user. */
public class InvalidPriceException extends InvalidProductDataException {
    public InvalidPriceException(String message) {
        super(message);
    }
}
