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

    private static BigDecimal amount(String value) {
        return new BigDecimal(value);
    }

    @Test
    void discountAppliesThePercentage() {
        assertThat(CouponRules.discount(DiscountType.PERCENTAGE, amount("20.00"), null, amount("10000.00")))
                .isEqualByComparingTo("2000.00");
    }

    @Test
    void discountAppliesADecimalPercentage() {
        assertThat(CouponRules.discount(DiscountType.PERCENTAGE, amount("12.50"), null, amount("10000.00")))
                .isEqualByComparingTo("1250.00");
    }

    @Test
    void discountAlwaysHasTwoDecimals() {
        assertThat(CouponRules.discount(DiscountType.PERCENTAGE, amount("20"), null, amount("10000")).scale())
                .isEqualTo(2);
        assertThat(CouponRules.discount(DiscountType.FIXED_AMOUNT, amount("5000"), null, amount("10000.00")).scale())
                .isEqualTo(2);
    }

    @Test
    void discountReturnsTheFixedAmount() {
        assertThat(CouponRules.discount(DiscountType.FIXED_AMOUNT, amount("5000.00"), null, amount("5000.01")))
                .isEqualByComparingTo("5000.00");
    }

    /** Rejecting a discount that covers the total belongs to the rejection rules (RF-30). */
    @Test
    void discountDoesNotTrimAFixedAmountAboveTheSubtotal() {
        assertThat(CouponRules.discount(DiscountType.FIXED_AMOUNT, amount("5000.00"), null, amount("3000.00")))
                .isEqualByComparingTo("5000.00");
    }

    @Test
    void discountStopsAtACapLowerThanThePercentage() {
        assertThat(CouponRules.discount(DiscountType.CAPPED_PERCENTAGE, amount("20.00"), amount("5000.00"), amount("40000.00")))
                .isEqualByComparingTo("5000.00");
    }

    @Test
    void discountIgnoresACapHigherThanThePercentage() {
        assertThat(CouponRules.discount(DiscountType.CAPPED_PERCENTAGE, amount("20.00"), amount("5000.00"), amount("10000.00")))
                .isEqualByComparingTo("2000.00");
    }

    @Test
    void discountRoundsHalfUp() {
        // 50 % of 0.01 is exactly 0.005; 99 % of 0.01 is 0.0099
        assertThat(CouponRules.discount(DiscountType.PERCENTAGE, amount("50.00"), null, amount("0.01")))
                .isEqualByComparingTo("0.01");
        assertThat(CouponRules.discount(DiscountType.PERCENTAGE, amount("99.00"), null, amount("0.01")))
                .isEqualByComparingTo("0.01");
    }

    @Test
    void discountRoundsExactHalfCentsUp() {
        // 50 % of 2.01 is exactly 1.005 (in double it was 1.00499..., which rounded down to 1.00)
        assertThat(CouponRules.discount(DiscountType.PERCENTAGE, amount("50.00"), null, amount("2.01")))
                .isEqualByComparingTo("1.01");
        // 5 % of 0.30 is exactly 0.015 (in double, 0.1 + 0.2 carried noise)
        assertThat(CouponRules.discount(DiscountType.PERCENTAGE, amount("5.00"), null, amount("0.30")))
                .isEqualByComparingTo("0.02");
    }
}
