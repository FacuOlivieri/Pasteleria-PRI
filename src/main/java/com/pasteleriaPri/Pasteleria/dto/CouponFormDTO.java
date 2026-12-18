package com.pasteleriaPri.Pasteleria.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** What the admin coupon form posts back. All text so that a bad value gets our message, not a 400. */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class CouponFormDTO {

    private String codeDTO;
    private String typeDTO;
    private String valueDTO;
    private String capDTO;
    private String usageLimitDTO;
    private String perClientLimitDTO;
    private String expiresOnDTO;
}
