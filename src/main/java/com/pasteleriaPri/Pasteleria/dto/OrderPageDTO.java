package com.pasteleriaPri.Pasteleria.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** One page of orders. The field names are the public JSON of GET /api/pasteleria/order, hence no DTO suffix. */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class OrderPageDTO {

    private List<OrderDTO> orders;
    // 1-based.
    private int page;
    private int totalPages;
    private long totalOrders;
}
