package com.pasteleriaPri.Pasteleria.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class OrderRequestDTO {

    private String destinationAddressDTO;

    // Optional: null means a guest checkout, and the order is created with no
    // client attached. The recipient fields below are what makes it reachable.
    private Long clientIdDTO;

    private String recipientNameDTO;
    private String recipientEmailDTO;
    private String recipientPhoneDTO;

    // OrderLineRequestDTO, not OrderProductDetailDTO: the incoming lines carry no
    // prices at all. The JSON property name is unchanged, so an existing client
    // keeps working - any unitPrice/subtotal it still sends is simply not part of
    // the type any more.
    private List<OrderLineRequestDTO> productDetailsDTO;
}
