package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.CheckoutFormDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderDTO;

public interface ICheckoutService {

    /**
     * An empty form, or one already filled in from the signed-in account.
     * Never null, so the template always has something to bind to.
     */
    CheckoutFormDTO prefillForm();

    /**
     * Turns the session cart plus this form into a saved order and empties the
     * cart. Works signed in or as a guest.
     *
     * @throws IllegalStateException when the cart is empty - there is no such
     *                               thing as an order with no lines.
     */
    OrderDTO placeOrder(CheckoutFormDTO form);
}
