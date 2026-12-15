package com.pasteleriaPri.Pasteleria.exception;

/** A valid product image could not be written to disk. */
public class ImageStorageException extends InvalidProductDataException {
    public ImageStorageException(String message) {
        super(message);
    }
}
