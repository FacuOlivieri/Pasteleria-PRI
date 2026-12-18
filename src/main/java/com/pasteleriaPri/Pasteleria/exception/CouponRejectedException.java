package com.pasteleriaPri.Pasteleria.exception;

/** The buyer's coupon cannot be applied; the message is shown to them. */
public class CouponRejectedException extends RuntimeException {

    public CouponRejectedException(String message) {
        super(message);
    }
}
