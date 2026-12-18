package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.AdminProductFormDTO;
import com.pasteleriaPri.Pasteleria.dto.ProductDTO;
import com.pasteleriaPri.Pasteleria.dto.ProductTypeDTO;
import com.pasteleriaPri.Pasteleria.exception.InvalidImageTypeException;
import com.pasteleriaPri.Pasteleria.exception.InvalidPriceException;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import com.pasteleriaPri.Pasteleria.helpers.Validator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

@Service
public class AdminProductService implements IAdminProductService {

    @Autowired
    private IProductService productService;

    @Autowired
    private IFileStorageService fileStorageService;

    @Override
    public List<ProductDTO> findAll() {
        return productService.findAll();
    }

    @Override
    public AdminProductFormDTO newForm() {
        // No blank row: image rows are now a read-only list of already-saved
        // images, nothing to show until the first upload is saved.
        return new AdminProductFormDTO();
    }

    @Override
    public AdminProductFormDTO editForm(Long id) {
        ProductDTO product = productService.findById(id)
                .orElseThrow(() -> new NotFoundException("Product not found"));

        List<String> images = product.getImagesDTO() != null
                ? new ArrayList<>(product.getImagesDTO())
                : new ArrayList<>();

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
        // Checked before toProductDTO writes the images, so a bad price leaves no orphan files.
        Validator.priceError(form.getProdPriceDTO()).ifPresent(error -> {
            // A missing product is a 404, not a data error (spec 004, RF-21).
            if (form.getIdDTO() != null) {
                productService.findById(form.getIdDTO());
            }
            throw new InvalidPriceException(error);
        });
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
        List<String> images = cleanImages(form.getImagesDTO());
        images.addAll(storeNewImages(form.getNewImageFilesDTO()));

        return ProductDTO.builder()
                .prodNameDTO(trimmed(form.getProdNameDTO()))
                .prodPriceDTO(form.getProdPriceDTO())
                .prodDescriptionDTO(trimmed(form.getProdDescriptionDTO()))
                // Only the id travels. ProductService resolves the real category
                // row from it - building one here would insert a duplicate.
                .productTypeDTO(form.getProductTypeIdDTO() != null
                        ? ProductTypeDTO.builder().idProductTypeDTO(form.getProductTypeIdDTO()).build()
                        : null)
                .imagesDTO(images)
                .build();
    }

    /**
     * Every file is validated before any of them is written to disk, so one bad
     * file in a batch of three never leaves the first two stranded on disk with
     * nothing saved to the product that reference them.
     */
    private List<String> storeNewImages(List<MultipartFile> files) {
        List<String> stored = new ArrayList<>();
        if (files == null || files.isEmpty()) {
            return stored;
        }

        List<MultipartFile> realFiles = new ArrayList<>();
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) {
                continue;
            }
            if (!Validator.validateImageFile(file)) {
                throw new InvalidImageTypeException("Las imágenes deben ser archivos JPG o PNG.");
            }
            realFiles.add(file);
        }

        for (MultipartFile file : realFiles) {
            stored.add(fileStorageService.store(file));
        }
        return stored;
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
