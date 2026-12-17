package com.pasteleriaPri.Pasteleria.helpers;

import com.pasteleriaPri.Pasteleria.entity.DiscountType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class CouponRulesTest {

    @Test
    void normalizeCodeTrimsAndUppercases() {
        assertThat(CouponRules.normalizeCode(" verano20 ")).isEqualTo("VERANO20");
    }

    @Test
    void normalizeCodeTurnsNullIntoEmpty() {
        assertThat(CouponRules.normalizeCode(null)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"AB12", "VERANO20", "ABCDEFGHIJ1234567890"})
    void acceptsCodesOfFourToTwentyLettersOrDigits(String code) {
        assertThat(CouponRules.hasValidCodeFormat(code)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "ABC", "ABCDEFGHIJ12345678901", "VERANO 20", "AÑO2026", "VERÁNO", "VERANO-20", "20%OFF"})
    void rejectsBadLengthSpacesAccentsAndSymbols(String code) {
        assertThat(CouponRules.hasValidCodeFormat(code)).isFalse();
    }

    @Test
    void moneyRoundsHalfUpToTwoDecimals() {
        assertThat(CouponRules.money(new BigDecimal("100.555"))).isEqualTo(new BigDecimal("100.56"));
        assertThat(CouponRules.money(new BigDecimal("0.004"))).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void discountAppliesThePercentage() {
        assertThat(CouponRules.discount(DiscountType.PERCENTAGE, 20, null, 10000)).isEqualTo(2000.0);
    }

    @Test
    void discountAppliesADecimalPercentage() {
        assertThat(CouponRules.discount(DiscountType.PERCENTAGE, 12.5, null, 10000)).isEqualTo(1250.0);
    }

    @Test
    void discountReturnsTheFixedAmount() {
        assertThat(CouponRules.discount(DiscountType.FIXED_AMOUNT, 5000, null, 5000.01)).isEqualTo(5000.0);
    }

    /** Rejecting a discount that covers the total belongs to the rejection rules (RF-30). */
    @Test
    void discountDoesNotTrimAFixedAmountAboveTheSubtotal() {
        assertThat(CouponRules.discount(DiscountType.FIXED_AMOUNT, 5000, null, 3000)).isEqualTo(5000.0);
    }

    @Test
    void discountStopsAtACapLowerThanThePercentage() {
        assertThat(CouponRules.discount(DiscountType.CAPPED_PERCENTAGE, 20, 5000.0, 40000)).isEqualTo(5000.0);
    }

    @Test
    void discountIgnoresACapHigherThanThePercentage() {
        assertThat(CouponRules.discount(DiscountType.CAPPED_PERCENTAGE, 20, 5000.0, 10000)).isEqualTo(2000.0);
    }

    @Test
    void discountRoundsHalfUp() {
        // 50 % of 0.01 is exactly 0.005; 99 % of 0.01 is 0.0099
        assertThat(CouponRules.discount(DiscountType.PERCENTAGE, 50, null, 0.01)).isEqualTo(0.01);
        assertThat(CouponRules.discount(DiscountType.PERCENTAGE, 99, null, 0.01)).isEqualTo(0.01);
    }

    @Test
    void discountIsNotAffectedByDoubleArithmeticErrors() {
        // In double, 2.01 * 50 / 100 is 1.00499999..., which would round down to 1.00
        assertThat(CouponRules.discount(DiscountType.PERCENTAGE, 50, null, 2.01)).isEqualTo(1.01);
        // 0.1 + 0.2 is 0.30000000000000004; 5 % of 0.30 is 0.015
        assertThat(CouponRules.discount(DiscountType.PERCENTAGE, 5, null, 0.1 + 0.2)).isEqualTo(0.02);
    }
}
