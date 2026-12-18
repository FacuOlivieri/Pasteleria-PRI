package com.pasteleriaPri.Pasteleria.exception;

import java.util.List;

/** Every message of a rejected coupon form. */
public class InvalidCouponDataException extends RuntimeException {

    private final List<String> messages;

    public InvalidCouponDataException(List<String> messages) {
        super(String.join(" ", messages));
        this.messages = List.copyOf(messages);
    }

    public List<String> getMessages() {
        return messages;
    }
}
