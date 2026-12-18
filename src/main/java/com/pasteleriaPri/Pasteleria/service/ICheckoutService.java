package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.CheckoutFormDTO;
import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.dto.CouponPreviewDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderDTO;

public interface ICheckoutService {

    /**
     * An empty form, or one already filled in from the signed-in account.
     * A null client means a guest.
     * Never null, so the template always has something to bind to.
     */
    CheckoutFormDTO prefillForm(ClientDTO client);

    /**
     * Turns the session cart plus this form into a saved order and empties the
     * cart. Works signed in or as a guest. A null client
     * places the order without an account.
     *
     * @throws IllegalStateException when the cart is empty - there is no such
     *                               thing as an order with no lines.
     */
    OrderDTO placeOrder(CheckoutFormDTO form, ClientDTO client);

    /** The cart priced with this coupon. Guests are rejected. */
    CouponPreviewDTO previewCoupon(String code, ClientDTO client);
}
