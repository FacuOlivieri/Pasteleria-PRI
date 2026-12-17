package com.pasteleriaPri.Pasteleria.dto;

import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One saved order line on the way OUT: what was bought, how many, and what it
 * cost at the time. Response shape only - a request that wanted to state a price
 * uses OrderLineRequestDTO, which has none, because the server is the only thing
 * allowed to decide what anything costs.
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class OrderProductDetailDTO {

    private Long productIdDTO;
    private String productNameDTO;
    private Integer quantityDTO;
    private BigDecimal unitPriceDTO;
    private BigDecimal subtotalDTO;
}
