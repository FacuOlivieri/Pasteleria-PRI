package com.pasteleriaPri.Pasteleria.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** An applied coupon: what the buyer saves and what they pay. */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class CouponPreviewDTO {

    private String codeDTO;
    private BigDecimal subtotalDTO;
    private BigDecimal discountDTO;
    private BigDecimal totalDTO;
}
