package com.pasteleriaPri.Pasteleria.dto;

import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

/**
 * What the admin product form posts back.
 *
 * Flatter than ProductDTO on purpose: a {@code <select>} submits a category id,
 * not a nested ProductTypeDTO object, and the image list is a plain list of paths
 * the form can grow a row at a time. AdminProductService is what turns this into
 * the ProductDTO the product service already understands.
 */
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class AdminProductFormDTO {

    /** Null when creating, set when editing. */
    private Long idDTO;

    private String prodNameDTO;
    private BigDecimal prodPriceDTO;
    private String prodDescriptionDTO;

    /** Id of an existing ProductType. Optional - a product may have no category. */
    private Long productTypeIdDTO;

    /**
     * Image paths under /images, in display order - the first one is the card
     * thumbnail and the slider's opening frame.
     *
     * Initialised rather than left null so Thymeleaf can bind indexed fields
     * ({@code imagesDTO[0]}) without the template having to create the list.
     */
    @Builder.Default
    private List<String> imagesDTO = new ArrayList<>();

    /**
     * Freshly-picked files from the browser's file input, separate from
     * imagesDTO on purpose: imagesDTO is the already-saved paths, this is only
     * what the pastry shop just selected on this submit. AdminProductService
     * stores each one and appends the resulting path to imagesDTO.
     */
    @Builder.Default
    private List<MultipartFile> newImageFilesDTO = new ArrayList<>();
}
