package com.pasteleriaPri.Pasteleria.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One requested line on the way IN: what to buy and how many.
 *
 * Deliberately has no price. OrderProductDetailDTO - the shape that travels back
 * out - carries unitPrice and subtotal, and for a while this request reused it.
 * Nothing ever read those two fields, but leaving them on the input type invited
 * the mistake: the next reader sees a getter and assumes it means something. A
 * value the server must not trust should not be expressible in the type the
 * server receives.
 *
 * The prices come from the product rows in OrderService.createOrder, which is
 * the only place that decides what anything costs.
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class OrderLineRequestDTO {

    private Long productIdDTO;
    private Integer quantityDTO;
}
