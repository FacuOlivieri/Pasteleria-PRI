package com.pasteleriaPri.Pasteleria.helpers;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// assertEquals on BigDecimal uses equals(), so these assertions also check the scale.
class MoneyTest {

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    @Test
    void sum_tenPlusTwentyCents_isExactlyThirtyCents() {
        assertEquals(money("0.30"), Money.sum(List.of(money("0.10"), money("0.20"))));
    }

    @Test
    void sum_empty_isZeroWithScale2() {
        assertEquals(money("0.00"), Money.sum(List.of()));
        assertEquals(money("0.00"), Money.ZERO);
    }

    @Test
    void sum_largestTotal_keepsEveryCent() {
        assertEquals(money("9999999999999.99"),
                Money.sum(List.of(money("9999999999999.98"), money("0.01"))));
    }

    @Test
    void lineSubtotal_threeTimesTenCents_isThirtyCents() {
        assertEquals(money("0.30"), Money.lineSubtotal(money("0.10"), 3));
    }

    @Test
    void lineSubtotal_largeAmounts_areExact() {
        assertEquals(money("9899999.01"), Money.lineSubtotal(money("99999.99"), 99));
        assertEquals(money("9899999999.01"), Money.lineSubtotal(money("99999999.99"), 99));
    }

    @Test
    void normalize_leavesExactlyTwoDecimals() {
        assertEquals(money("10.50"), Money.normalize(money("10.5")));
        assertEquals(money("10.50"), Money.normalize(money("10.500")));
    }

    @Test
    void normalize_neverRounds() {
        assertThrows(ArithmeticException.class, () -> Money.normalize(money("10.005")));
    }
}
