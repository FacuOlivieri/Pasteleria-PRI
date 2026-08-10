package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.AdminProductFormDTO;
import com.pasteleriaPri.Pasteleria.dto.ProductDTO;
import com.pasteleriaPri.Pasteleria.dto.ProductTypeDTO;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class AdminProductService implements IAdminProductService {

    @Autowired
    private IProductService productService;

    @Override
    public List<ProductDTO> findAll() {
        return productService.findAll();
    }

    @Override
    public AdminProductFormDTO newForm() {
        // One blank row so the form opens with an image field already visible.
        AdminProductFormDTO form = new AdminProductFormDTO();
        form.getImagesDTO().add("");
        return form;
    }

    @Override
    public AdminProductFormDTO editForm(Long id) {
        ProductDTO product = productService.findById(id)
                .orElseThrow(() -> new NotFoundException("Product not found"));

        List<String> images = product.getImagesDTO() != null
                ? new ArrayList<>(product.getImagesDTO())
                : new ArrayList<>();
        if (images.isEmpty()) {
            images.add("");
        }

        return AdminProductFormDTO.builder()
                .idDTO(product.getIdProductDTO())
                .prodNameDTO(product.getProdNameDTO())
                .prodPriceDTO(product.getProdPriceDTO())
                .prodDescriptionDTO(product.getProdDescriptionDTO())
                .productTypeIdDTO(product.getProductTypeDTO() != null
                        ? product.getProductTypeDTO().getIdProductTypeDTO()
                        : null)
                .imagesDTO(images)
                .build();
    }

    @Override
    public ProductDTO save(AdminProductFormDTO form) {
        ProductDTO productDTO = toProductDTO(form);

        // One method for both because the form is the same form; the id is the
        // only thing that says whether this is a new product or an edit.
        return form.getIdDTO() == null
                ? productService.save(productDTO)
                : productService.update(form.getIdDTO(), productDTO);
    }

    @Override
    public void delete(Long id) {
        productService.deleteById(id);
    }

    /////////////////////////////////////// Métodos HELPERS  ///////////////////////////////////////

    private ProductDTO toProductDTO(AdminProductFormDTO form) {
        return ProductDTO.builder()
                .prodNameDTO(trimmed(form.getProdNameDTO()))
                .prodPriceDTO(form.getProdPriceDTO())
                .prodDescriptionDTO(trimmed(form.getProdDescriptionDTO()))
                // Only the id travels. ProductService resolves the real category
                // row from it - building one here would insert a duplicate.
                .productTypeDTO(form.getProductTypeIdDTO() != null
                        ? ProductTypeDTO.builder().idProductTypeDTO(form.getProductTypeIdDTO()).build()
                        : null)
                .imagesDTO(cleanImages(form.getImagesDTO()))
                .build();
    }

    /**
     * Drops the rows the pastry shop left empty. The form always renders at least
     * one image input, so a product with no photos posts back a list of blanks -
     * saving those would give the catalog empty {@code <img src="">} tags.
     */
    private List<String> cleanImages(List<String> images) {
        List<String> cleaned = new ArrayList<>();
        if (images == null) {
            return cleaned;
        }

        for (String image : images) {
            if (image != null && !image.trim().isEmpty()) {
                cleaned.add(image.trim());
            }
        }
        return cleaned;
    }

    private String trimmed(String value) {
        return value == null ? null : value.trim();
    }
}
