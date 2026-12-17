package com.pasteleriaPri.Pasteleria.helpers;

import com.pasteleriaPri.Pasteleria.entity.DiscountType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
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
    public static final String GUEST = "Iniciá sesión para usar un cupón.";
    public static final String INVALID = "El código de cupón no es válido.";
    public static final String EXPIRED = "Este cupón está vencido.";
    public static final String EXHAUSTED = "Este cupón ya alcanzó su límite de usos.";
    public static final String CLIENT_EXHAUSTED = "Ya usaste este cupón el máximo de veces permitido.";
    public static final String COVERS_TOTAL = "El descuento del cupón no puede cubrir el total del pedido.";

    private static final Pattern CODE_PATTERN = Pattern.compile("[A-Z0-9]{4,20}");

    public static String normalizeCode(String raw) {
        return raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
    }

    /** Expects a code already passed through {@link #normalizeCode}. */
    public static boolean hasValidCodeFormat(String normalized) {
        return CODE_PATTERN.matcher(normalized).matches();
    }

    public static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Discount in money for a subtotal (RF-34, RF-35).
     * <ul>
     *   <li>Compute in BigDecimal, converting each double with {@code BigDecimal.valueOf}.</li>
     *   <li>Round the subtotal with {@link #money} before using it (a sum of doubles carries noise).</li>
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
    public static double discount(DiscountType type, double value, Double cap, double subtotal) {
        BigDecimal base = money(BigDecimal.valueOf(subtotal));
        BigDecimal amount = BigDecimal.valueOf(value);
        BigDecimal percentage = base.multiply(amount).movePointLeft(2);
        BigDecimal result = switch (type) {
            case PERCENTAGE -> percentage;
            case FIXED_AMOUNT -> amount;
            case CAPPED_PERCENTAGE -> percentage.min(BigDecimal.valueOf(cap));
        };
        return money(result).doubleValue();
    }
}
