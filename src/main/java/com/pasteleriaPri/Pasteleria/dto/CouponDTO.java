package com.pasteleriaPri.Pasteleria.dto;

import com.pasteleriaPri.Pasteleria.entity.DiscountType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One row of the admin coupon list. */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class CouponDTO {

    private Long idDTO;
    private String codeDTO;
    private DiscountType discountTypeDTO;
    private BigDecimal discountValueDTO;
    private BigDecimal maxDiscountDTO;
    private Integer usedCountDTO;
    private Integer usageLimitDTO;
    private Integer perClientLimitDTO;
    private LocalDate expiresOnDTO;
    private Boolean activeDTO;
    private String statusLabelDTO;
}
