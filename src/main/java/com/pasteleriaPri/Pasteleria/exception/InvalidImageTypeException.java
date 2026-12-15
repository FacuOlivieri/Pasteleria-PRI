package com.pasteleriaPri.Pasteleria.exception;

/** An uploaded product image is not a JPG or PNG file. */
public class InvalidImageTypeException extends InvalidProductDataException {
    public InvalidImageTypeException(String message) {
        super(message);
    }
}
