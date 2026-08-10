package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.AdminProductFormDTO;
import com.pasteleriaPri.Pasteleria.dto.ProductDTO;

import java.util.List;

/**
 * The admin panel's view of the catalog. It does not re-implement product
 * persistence - IProductService still owns that - it only translates between the
 * form the pastry shop fills in and the DTO that service expects.
 */
public interface IAdminProductService {

    /** Every product, for the management table. */
    List<ProductDTO> findAll();

    /** An empty form for a new product. */
    AdminProductFormDTO newForm();

    /** The form filled in from an existing product. */
    AdminProductFormDTO editForm(Long id);

    /** Creates a product, or updates it when the form carries an id. */
    ProductDTO save(AdminProductFormDTO form);

    void delete(Long id);
}
