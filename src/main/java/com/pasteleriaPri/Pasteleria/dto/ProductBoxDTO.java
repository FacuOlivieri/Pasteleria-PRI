package com.pasteleriaPri.Pasteleria.dto;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.entity.BoxSize;
import com.pasteleriaPri.Pasteleria.entity.BoxType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class ProductBoxDTO {

    private BigDecimal totalPriceDTO;
    private BoxType boxTypeDTO;
    private BoxSize boxSizeDTO;
    private List<ProductDTO> productsDTO;
}
