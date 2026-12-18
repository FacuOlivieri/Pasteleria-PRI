package com.pasteleriaPri.Pasteleria.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * What the checkout form collects. It is not an OrderRequestDTO: the address is
 * still split into the fields a person types. CheckoutService
 * sends the applied coupon apart from the request, so the API cannot use it. CheckoutService is what turns one into the other.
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

    /** What the buyer typed in the coupon field. */
    private String couponDTO;

    /** The coupon whose discount the buyer has seen; travels in a hidden field. */
    private String appliedCouponDTO;
}
