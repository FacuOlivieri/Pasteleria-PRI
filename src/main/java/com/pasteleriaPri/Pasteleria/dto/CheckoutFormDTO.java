package com.pasteleriaPri.Pasteleria.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * What the checkout form collects. It is not an OrderRequestDTO: the address is
 * still split into the fields a person types, and the coupon has no meaning to
 * the order layer yet. CheckoutService is what turns one into the other.
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class CheckoutFormDTO {

    private String recipientNameDTO;
    private String recipientEmailDTO;
    private String recipientPhoneDTO;

    private String streetDTO;

    /** Optional - plenty of addresses are a house. */
    private String apartmentDTO;

    private String postalCodeDTO;
    private String cityDTO;

    /**
     * Collected but not used yet: there is no discount logic anywhere in the
     * project, so nothing reads this and nothing persists it. It exists so the
     * form is the shape it needs to be when that logic arrives.
     */
    private String couponDTO;
}
