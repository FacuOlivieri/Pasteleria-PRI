package com.pasteleriaPri.Pasteleria.helpers;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;

/** Exact money arithmetic: amounts keep scale 2 and are never rounded. */
public class Money {

    public static final BigDecimal ZERO = new BigDecimal("0.00");

    /** Only for already validated prices: throws instead of rounding. */
    public static BigDecimal normalize(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    public static BigDecimal lineSubtotal(BigDecimal unitPrice, int quantity) {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }

    /** Starts at ZERO so an empty sum is 0.00, not 0. */
    public static BigDecimal sum(Collection<BigDecimal> amounts) {
        return amounts.stream().reduce(ZERO, BigDecimal::add);
    }
}
