package com.pasteleriaPri.Pasteleria.helpers;

import com.pasteleriaPri.Pasteleria.dto.CouponFormDTO;
import com.pasteleriaPri.Pasteleria.entity.DiscountType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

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

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);

    private static CouponFormDTO.CouponFormDTOBuilder form() {
        return CouponFormDTO.builder().codeDTO("VERANO20").typeDTO("PERCENTAGE").valueDTO("20")
                .usageLimitDTO("10");
    }

    private static List<String> errors(CouponFormDTO.CouponFormDTOBuilder form) {
        return CouponRules.validateCreation(form.build(), false, TODAY);
    }

    @Test
    void aValidFormHasNoErrors() {
        assertThat(errors(form().perClientLimitDTO("10").expiresOnDTO("2026-12-15"))).isEmpty();
    }

    @Test
    void codeErrors() {
        assertThat(errors(form().codeDTO("  "))).containsExactly(CouponRules.CODE_REQUIRED);
        assertThat(errors(form().codeDTO("ab"))).containsExactly(CouponRules.CODE_FORMAT);
        assertThat(CouponRules.validateCreation(form().build(), true, TODAY)).containsExactly(CouponRules.CODE_TAKEN);
    }

    @ParameterizedTest
    @ValueSource(strings = {"1", "12.5", "12.25", "12.500", "99"})
    void acceptsPercentages(String value) {
        assertThat(errors(form().valueDTO(value))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "abc", "0.5", "99.001", "99.5", "100", "0.005"})
    void rejectsPercentagesOutOfRange(String value) {
        assertThat(errors(form().valueDTO(value))).containsExactly(CouponRules.PERCENT_RANGE);
    }

    @Test
    void rejectsAPercentageWithThreeDecimals() {
        assertThat(errors(form().valueDTO("12.345"))).containsExactly(CouponRules.PERCENT_DECIMALS);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {
            "NULL, positive", "abc, positive", "0, positive", "-1, positive",
            "0.004, decimals", "100.555, decimals", "100000000.001, decimals", "1e-999999999, decimals",
            "100000000.00, max", "1e999999999, max",
            "0.01, ok", "10.500, ok", "99999999.99, ok"})
    void checksTheFixedAmountAndTheCapLikeAPrice(String value, String expected) {
        List<String> amount = switch (expected) {
            case "positive" -> List.of(CouponRules.AMOUNT_POSITIVE);
            case "decimals" -> List.of(CouponRules.AMOUNT_DECIMALS);
            case "max" -> List.of(CouponRules.AMOUNT_MAX);
            default -> List.of();
        };
        List<String> cap = switch (expected) {
            case "positive" -> List.of(CouponRules.CAP_POSITIVE);
            case "decimals" -> List.of(CouponRules.CAP_DECIMALS);
            case "max" -> List.of(CouponRules.CAP_MAX);
            default -> List.of();
        };
        assertThat(errors(form().typeDTO("FIXED_AMOUNT").valueDTO(value))).isEqualTo(amount);
        assertThat(errors(form().typeDTO("CAPPED_PERCENTAGE").capDTO(value))).isEqualTo(cap);
    }

    @Test
    void ignoresTheCapForOtherTypes() {
        assertThat(errors(form().capDTO("1.234"))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "0", "-1", "2.5", "abc", "99999999999"})
    void rejectsBadLimits(String limit) {
        assertThat(errors(form().usageLimitDTO(limit))).containsExactly(CouponRules.LIMIT_POSITIVE);
        if (!limit.isEmpty()) {
            assertThat(errors(form().perClientLimitDTO(limit))).containsExactly(CouponRules.CLIENT_LIMIT_POSITIVE);
        }
    }

    @Test
    void rejectsAClientLimitAboveTheTotal() {
        assertThat(errors(form().perClientLimitDTO("11"))).containsExactly(CouponRules.CLIENT_LIMIT_ABOVE_TOTAL);
    }

    @Test
    void checksTheExpiryDate() {
        assertThat(errors(form().expiresOnDTO("2026-12-14"))).containsExactly(CouponRules.EXPIRY_IN_PAST);
        assertThat(errors(form().expiresOnDTO("abc"))).containsExactly(CouponRules.EXPIRY_INVALID);
        assertThat(errors(form().expiresOnDTO("2026-13-40"))).containsExactly(CouponRules.EXPIRY_INVALID);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "OTRO"})
    void anUnknownTypeSkipsTheChecksThatDependOnIt(String type) {
        assertThat(errors(form().typeDTO(type).valueDTO("abc").capDTO("-1")))
                .containsExactly(CouponRules.TYPE_REQUIRED);
    }

    @Test
    void returnsEveryMessageInFieldOrder() {
        CouponFormDTO.CouponFormDTOBuilder bad = form().codeDTO("").typeDTO("CAPPED_PERCENTAGE").valueDTO("100")
                .capDTO("0").usageLimitDTO("0").perClientLimitDTO("x").expiresOnDTO("2026-12-14");

        assertThat(errors(bad)).containsExactly(CouponRules.CODE_REQUIRED, CouponRules.PERCENT_RANGE,
                CouponRules.CAP_POSITIVE, CouponRules.LIMIT_POSITIVE, CouponRules.CLIENT_LIMIT_POSITIVE,
                CouponRules.EXPIRY_IN_PAST);
    }
}
