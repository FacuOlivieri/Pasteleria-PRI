package com.pasteleriaPri.Pasteleria.helpers;

import com.pasteleriaPri.Pasteleria.entity.OrderState;

import java.util.Arrays;
import java.util.Optional;

/**
 * Turns the raw "state" query parameter of the order list into an OrderState.
 * Matching is exact (no trim, no case folding) so the URL has one canonical form.
 */
public class OrderStateFilter {

    public static Optional<OrderState> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        return Arrays.stream(OrderState.values())
                .filter(s -> s.name().equals(raw))
                .findFirst();
    }

    public static boolean isInvalid(String raw) {
        return raw != null && !raw.isBlank() && parse(raw).isEmpty();
    }
}
