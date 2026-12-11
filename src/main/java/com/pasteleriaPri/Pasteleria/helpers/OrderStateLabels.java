package com.pasteleriaPri.Pasteleria.helpers;

import com.pasteleriaPri.Pasteleria.entity.OrderState;

/**
 * Spanish, customer-facing text for OrderState - shared by the status-update
 * email and the admin order templates so both describe a state the same way.
 * Called from Thymeleaf via T(...) static-method syntax, same as any other
 * static helper in this package.
 */
public class OrderStateLabels {

    public static String label(OrderState state) {
        if (state == null) {
            return "";
        }
        return switch (state) {
            case confirmation -> "Confirmado";
            case preparation -> "En preparación";
            case output -> "Listo para salir";
            case delivery -> "En camino";
            case received -> "Entregado";
        };
    }

    public static String blurb(OrderState state) {
        if (state == null) {
            return "";
        }
        return switch (state) {
            case confirmation -> "Recibimos tu pedido y lo estamos revisando.";
            case preparation -> "Tu pedido ya se está preparando en el obrador.";
            case output -> "Tu pedido está listo y por salir hacia el destino.";
            case delivery -> "Tu pedido está en camino.";
            case received -> "Tu pedido fue entregado. ¡Que lo disfrutes!";
        };
    }
}
