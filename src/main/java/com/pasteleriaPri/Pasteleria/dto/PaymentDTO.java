package com.pasteleriaPri.Pasteleria.dto;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.entity.PaymentType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class PaymentDTO {

    private BigDecimal paymentAmountDTO;
    private PaymentType paymentTypeDTO;
}
