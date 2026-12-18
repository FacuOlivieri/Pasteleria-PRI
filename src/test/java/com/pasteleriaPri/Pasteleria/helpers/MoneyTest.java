package com.pasteleriaPri.Pasteleria.helpers;

import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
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

    // Only the returned value is inspected: expanding the raw input would exhaust the heap.
    @ParameterizedTest
    @CsvSource({
            "1e999999999, 1e20",
            "-1e999999999, -1e20",
            "1e-999999999, 1e-20",
            "-1e-999999999, -1e-20",
            "0e999999999, 0e20",
            "0e-999999999, 0e-20"
    })
    void boundLimitReplacesExtremeExponents(BigDecimal limit, BigDecimal bounded) {
        assertThat(Money.boundLimit(limit)).isEqualTo(bounded);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.3", "0.30", "-5", "10.5", "1e3", "500000000", "0.0005", "99999999.99"})
    void boundLimitKeepsOrdinaryValues(String typed) {
        BigDecimal limit = new BigDecimal(typed);

        assertThat(Money.boundLimit(limit)).isSameAs(limit);
    }

    @Test
    void boundLimitKeepsNull() {
        assertThat(Money.boundLimit(null)).isNull();
    }

    @Test
    void trailingZerosAreNotDecimals() {
        assertThat(Money.hasAtMostTwoDecimals(new BigDecimal("10.500"))).isTrue();
        assertThat(Money.hasAtMostTwoDecimals(new BigDecimal("0.001"))).isFalse();
        assertThat(Money.hasAtMostTwoDecimals(new BigDecimal("1e999999999"))).isTrue();
    }
}
