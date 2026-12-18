package com.pasteleriaPri.Pasteleria.helpers;

import com.pasteleriaPri.Pasteleria.dto.CouponFormDTO;
import com.pasteleriaPri.Pasteleria.entity.Coupon;
import com.pasteleriaPri.Pasteleria.entity.DiscountType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/** Pure coupon rules (spec 005): no Spring, no repositories. */
public class CouponRules {

    public static final String CODE_REQUIRED = "El código es obligatorio.";
    public static final String CODE_FORMAT = "El código debe tener entre 4 y 20 letras o números, sin espacios ni símbolos.";
    public static final String CODE_TAKEN = "Ya existe un cupón con ese código.";
    public static final String PERCENT_RANGE = "El porcentaje debe ser un número entre 1 y 99.";
    public static final String AMOUNT_POSITIVE = "El monto del descuento debe ser mayor a 0.";
    public static final String CAP_POSITIVE = "El tope debe ser mayor a 0.";
    public static final String LIMIT_POSITIVE = "El límite de usos debe ser un número entero mayor a 0.";
    public static final String CLIENT_LIMIT_POSITIVE = "El límite de usos por cliente debe ser un número entero mayor a 0.";
    public static final String CLIENT_LIMIT_ABOVE_TOTAL = "El límite por cliente no puede ser mayor que el límite total.";
    public static final String EXPIRY_IN_PAST = "La fecha de vencimiento no puede ser anterior a hoy.";
    public static final String TYPE_REQUIRED = "Elegí un tipo de descuento.";
    public static final String EXPIRY_INVALID = "La fecha de vencimiento no es válida.";
    public static final String AMOUNT_DECIMALS = "El monto fijo no puede tener más de 2 decimales.";
    public static final String AMOUNT_MAX = "El monto fijo no puede superar $ 99.999.999,99.";
    public static final String CAP_DECIMALS = "El tope no puede tener más de 2 decimales.";
    public static final String CAP_MAX = "El tope no puede superar $ 99.999.999,99.";
    public static final String PERCENT_DECIMALS = "El porcentaje no puede tener más de 2 decimales.";
    public static final String GUEST = "Iniciá sesión para usar un cupón.";
    public static final String INVALID = "El código de cupón no es válido.";
    public static final String EXPIRED = "Este cupón está vencido.";
    public static final String EXHAUSTED = "Este cupón ya alcanzó su límite de usos.";
    public static final String CLIENT_EXHAUSTED = "Ya usaste este cupón el máximo de veces permitido.";
    public static final String COVERS_TOTAL = "El descuento del cupón no puede cubrir el total del pedido.";

    private static final Pattern CODE_PATTERN = Pattern.compile("[A-Z0-9]{4,20}");

    public static String normalizeCode(String raw) {
        if (raw == null) {
            return "";
        }
        // Only a-z: toUpperCase alone would turn "ß" into "SS" and let it pass the format check.
        StringBuilder code = new StringBuilder(raw.trim());
        for (int i = 0; i < code.length(); i++) {
            char c = code.charAt(i);
            if (c >= 'a' && c <= 'z') {
                code.setCharAt(i, Character.toUpperCase(c));
            }
        }
        return code.toString();
    }

    /** Expects a code already passed through {@link #normalizeCode}. */
    public static boolean hasValidCodeFormat(String normalized) {
        return CODE_PATTERN.matcher(normalized).matches();
    }

    private static final BigDecimal MAX_PERCENT = new BigDecimal("99");

    /** Every message that applies, at most one per field, in the order of the form (RF-14). */
    public static List<String> validateCreation(CouponFormDTO form, boolean codeTaken, LocalDate today) {
        List<String> errors = new ArrayList<>();

        String code = normalizeCode(form.getCodeDTO());
        if (code.isEmpty()) {
            errors.add(CODE_REQUIRED);
        } else if (!hasValidCodeFormat(code)) {
            errors.add(CODE_FORMAT);
        } else if (codeTaken) {
            errors.add(CODE_TAKEN);
        }

        DiscountType type = parseType(form.getTypeDTO());
        if (type == null) {
            errors.add(TYPE_REQUIRED);
        } else if (type == DiscountType.FIXED_AMOUNT) {
            amountError(parseDecimal(form.getValueDTO()), AMOUNT_POSITIVE, AMOUNT_DECIMALS, AMOUNT_MAX)
                    .ifPresent(errors::add);
        } else {
            BigDecimal percent = parseDecimal(form.getValueDTO());
            if (percent == null || percent.compareTo(BigDecimal.ONE) < 0 || percent.compareTo(MAX_PERCENT) > 0) {
                errors.add(PERCENT_RANGE);
            } else if (!Money.hasAtMostTwoDecimals(percent)) {
                errors.add(PERCENT_DECIMALS);
            }
            if (type == DiscountType.CAPPED_PERCENTAGE) {
                amountError(parseDecimal(form.getCapDTO()), CAP_POSITIVE, CAP_DECIMALS, CAP_MAX)
                        .ifPresent(errors::add);
            }
        }

        Integer limit = parsePositiveInt(form.getUsageLimitDTO());
        if (limit == null) {
            errors.add(LIMIT_POSITIVE);
        }
        if (!Validator.isBlank(form.getPerClientLimitDTO())) {
            Integer perClient = parsePositiveInt(form.getPerClientLimitDTO());
            if (perClient == null) {
                errors.add(CLIENT_LIMIT_POSITIVE);
            } else if (limit != null && perClient > limit) {
                errors.add(CLIENT_LIMIT_ABOVE_TOTAL);
            }
        }
        if (!Validator.isBlank(form.getExpiresOnDTO())) {
            LocalDate expiresOn = parseDate(form.getExpiresOnDTO());
            if (expiresOn == null) {
                errors.add(EXPIRY_INVALID);
            } else if (expiresOn.isBefore(today)) {
                errors.add(EXPIRY_IN_PAST);
            }
        }
        return errors;
    }

    /** Exact enum name, or null. */
    public static DiscountType parseType(String text) {
        return Arrays.stream(DiscountType.values()).filter(type -> type.name().equals(text)).findFirst().orElse(null);
    }

    /** Null when blank or not a number. Never rounds. */
    public static BigDecimal parseDecimal(String text) {
        try {
            return text == null ? null : new BigDecimal(text.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Null when blank, not a whole number, not positive or too big for an int. */
    public static Integer parsePositiveInt(String text) {
        try {
            int number = Integer.parseInt(text == null ? "" : text.trim());
            return number > 0 ? number : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Expects yyyy-MM-dd; null when unreadable. */
    public static LocalDate parseDate(String text) {
        try {
            return text == null ? null : LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    // Same order as Validator.priceError. Only compareTo and stripTrailingZeros: huge exponents stay cheap.
    private static Optional<String> amountError(BigDecimal amount, String positive, String decimals, String max) {
        if (amount == null || amount.signum() <= 0) {
            return Optional.of(positive);
        }
        if (!Money.hasAtMostTwoDecimals(amount)) {
            return Optional.of(decimals);
        }
        return amount.compareTo(Money.MAX_AMOUNT) > 0 ? Optional.of(max) : Optional.empty();
    }

    /** Whether what was typed is the applied coupon (RF-44). Null counts as empty. */
    public static boolean sameCode(String typed, String applied) {
        return normalizeCode(typed).equals(normalizeCode(applied));
    }

    /** A coupon is valid during the whole day of its expiry date. */
    public static boolean isExpired(LocalDate expiresOn, LocalDate today) {
        return expiresOn != null && today.isAfter(expiresOn);
    }

    /** Why the coupon cannot be applied, or empty. The order of the checks is RF-31. */
    public static Optional<String> rejection(Coupon coupon, int clientUses, BigDecimal subtotal, LocalDate today) {
        if (coupon == null || !coupon.getActive()) {
            return Optional.of(INVALID);
        }
        if (isExpired(coupon.getExpiresOn(), today)) {
            return Optional.of(EXPIRED);
        }
        if (coupon.getUsedCount() >= coupon.getUsageLimit()) {
            return Optional.of(EXHAUSTED);
        }
        if (coupon.getPerClientLimit() != null && clientUses >= coupon.getPerClientLimit()) {
            return Optional.of(CLIENT_EXHAUSTED);
        }
        BigDecimal discount = discount(coupon.getDiscountType(), coupon.getDiscountValue(),
                coupon.getMaxDiscount(), subtotal);
        return discount.compareTo(subtotal) >= 0 ? Optional.of(COVERS_TOTAL) : Optional.empty();
    }

    public static String statusLabel(Coupon coupon, LocalDate today) {
        if (isExpired(coupon.getExpiresOn(), today)) {
            return "Vencido";
        }
        return coupon.getActive() ? "Activo" : "Desactivado";
    }

    public static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Discount in money for a subtotal (RF-34, RF-35).
     * <ul>
     *   <li>Exact BigDecimal arithmetic: the only rounding is the final one.</li>
     *   <li>PERCENTAGE: subtotal * value / 100.</li>
     *   <li>FIXED_AMOUNT: value.</li>
     *   <li>CAPPED_PERCENTAGE: the smaller of the percentage and the cap.</li>
     *   <li>The result has 2 decimals, rounded half up.</li>
     *   <li>It never rejects nor trims a discount that covers the subtotal: that is the caller's job (RF-30).</li>
     * </ul>
     *
     * @param value percentage or fixed amount, depending on the type
     * @param cap   only used by CAPPED_PERCENTAGE, null otherwise
     */
    public static BigDecimal discount(DiscountType type, BigDecimal value, BigDecimal cap, BigDecimal subtotal) {
        BigDecimal percentage = subtotal.multiply(value).movePointLeft(2);
        BigDecimal result = switch (type) {
            case PERCENTAGE -> percentage;
            case FIXED_AMOUNT -> value;
            case CAPPED_PERCENTAGE -> percentage.min(cap);
        };
        return money(result);
    }
}
