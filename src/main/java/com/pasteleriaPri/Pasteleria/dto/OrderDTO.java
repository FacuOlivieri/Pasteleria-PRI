package com.pasteleriaPri.Pasteleria.dto;

import com.pasteleriaPri.Pasteleria.entity.OrderState;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class OrderDTO {

    private Long idOrderDTO;

    // Null when no coupon was used.
    private String couponCodeDTO;
    private BigDecimal subtotalDTO;
    private BigDecimal discountDTO;
    private String destinationAddressDTO;
    private Boolean isPaidDTO;
    private LocalDate orderDateDTO;
    private String recipientNameDTO;
    private String recipientEmailDTO;
    private String recipientPhoneDTO;
    private OrderState orderStateDTO;

    // Null for a guest order - nobody was signed in when it was placed.
    private ClientDTO clientDTO;
    private PaymentDTO paymentDTO;
    private List<OrderProductDetailDTO> orderDetailsDTO;
    private List<ProductBoxDTO> productBoxesDTO;
}
