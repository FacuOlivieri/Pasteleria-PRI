package com.pasteleriaPri.Pasteleria.helpers;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;

/** Exact money arithmetic: amounts keep scale 2 and are never rounded. */
public class Money {

    public static final BigDecimal ZERO = new BigDecimal("0.00");

    /** Largest price or coupon amount: fits DECIMAL(10,2). */
    public static final BigDecimal MAX_AMOUNT = new BigDecimal("99999999.99");

    private static final int MAX_EXPONENT = 20;

    /** Only for already validated prices: throws instead of rounding. */
    public static BigDecimal normalize(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    /** Trailing zeros are not extra decimals: 10.500 is valid. */
    public static boolean hasAtMostTwoDecimals(BigDecimal amount) {
        return amount.stripTrailingZeros().scale() <= 2;
    }

    public static BigDecimal lineSubtotal(BigDecimal unitPrice, int quantity) {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }

    /** Starts at ZERO so an empty sum is 0.00, not 0. */
    public static BigDecimal sum(Collection<BigDecimal> amounts) {
        return amounts.stream().reduce(ZERO, BigDecimal::add);
    }

    /**
     * Makes a user-typed filter limit safe to expand: "1e999999999" would exhaust the heap in
     * toPlainString or in the query. Stored prices have 2 decimals and are below 1e8, so the
     * replacements filter the same rows. Uses only cheap operations (no setScale, no arithmetic).
     */
    public static BigDecimal boundLimit(BigDecimal limit) {
        if (limit == null) {
            return null;
        }
        long integerDigits = (long) limit.precision() - limit.scale();
        if (integerDigits > MAX_EXPONENT) {
            return BigDecimal.valueOf(limit.signum(), -MAX_EXPONENT);
        }
        if (integerDigits < -MAX_EXPONENT) {
            return BigDecimal.valueOf(limit.signum(), MAX_EXPONENT);
        }
        return limit;
    }
}
