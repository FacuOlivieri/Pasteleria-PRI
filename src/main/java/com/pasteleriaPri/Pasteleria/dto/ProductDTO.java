package com.pasteleriaPri.Pasteleria.dto;

import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class ProductDTO {

    private Long idProductDTO;
    private String prodNameDTO;
    private BigDecimal prodPriceDTO;
    private String prodDescriptionDTO;
    private List<String> imagesDTO;
    private ProductTypeDTO productTypeDTO;
}
