package com.pasteleriaPri.Pasteleria.service;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.dto.ProductDTO;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.entity.ProductType;
import com.pasteleriaPri.Pasteleria.exception.HasDependenciesException;
import com.pasteleriaPri.Pasteleria.exception.InvalidPriceException;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import com.pasteleriaPri.Pasteleria.helpers.Mapper;
import com.pasteleriaPri.Pasteleria.helpers.Money;
import com.pasteleriaPri.Pasteleria.helpers.Validator;
import com.pasteleriaPri.Pasteleria.repository.OrderRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductBoxRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductTypeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class ProductService implements IProductService {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductTypeRepository productTypeRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private ProductBoxRepository productBoxRepository;

    @Override
    @Transactional
    public ProductDTO save(ProductDTO productDTO) {
        BigDecimal price = validPrice(productDTO.getProdPriceDTO());
        Product newProduct = Mapper.toProduct(productDTO);
        newProduct.setProdPrice(price);
        // Mapper.toProduct deliberately does not map the category, so without this
        // every product saved through the service landed with productType = null
        // and vanished from every catalog filter - silently, with no error.
        newProduct.setProductType(resolveProductType(productDTO));
        productRepository.save(newProduct);
        return Mapper.toProductDTO(newProduct);
    }

    // Product.productType is LAZY and Mapper.toProductDTO now reads it, so every
    // read path needs its own transaction. Without it the mapping happens after
    // the repository's transaction closed and only Spring Boot's open-in-view
    // default saves it — which is not there in a unit test or a scheduled job.
    @Override
    @Transactional(readOnly = true)
    public Optional<ProductDTO> findById(Long id) {
        return Optional.of(productRepository.findById(id).map(Mapper::toProductDTO).orElseThrow(() -> new NotFoundException("Product not found")));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductDTO> findAll() {
        List<Product> products = productRepository.findAll();
        List<ProductDTO> productDTOS = new ArrayList<>();

        for(Product product : products) {
            ProductDTO productDTO = Mapper.toProductDTO(product);
            productDTOS.add(productDTO);
        }

        return productDTOS;
    }

    @Override
    public void deleteById(Long id) {
        if (!productRepository.existsById(id)) {
            throw new NotFoundException("Product not found");
        }
        if (orderRepository.existsByOrderDetails_Product_IdProduct(id)
                || productBoxRepository.existsByProducts_IdProduct(id)) {
            throw new HasDependenciesException("Product is used by an order or a box");
        }
        productRepository.deleteById(id);
    }

    @Override
    @Transactional
    public ProductDTO update(Long id, ProductDTO product) {
        Product productToUpdate = productRepository.findById(id).orElseThrow(() -> new NotFoundException("Product not found"));
        BigDecimal price = validPrice(product.getProdPriceDTO());

        productToUpdate.setProdName(product.getProdNameDTO());
        productToUpdate.setProdPrice(price);
        productToUpdate.setProdDescription(product.getProdDescriptionDTO());
        productToUpdate.setImages(product.getImagesDTO() != null
                ? new ArrayList<>(product.getImagesDTO())
                : new ArrayList<>());
        productToUpdate.setProductType(resolveProductType(product));

        productRepository.save(productToUpdate);
        return Mapper.toProductDTO(productToUpdate);

    }

    /** Every write (web and API) goes through here, so no invalid price reaches the database. */
    private BigDecimal validPrice(BigDecimal price) {
        Validator.priceError(price).ifPresent(error -> {
            throw new InvalidPriceException(error);
        });
        return Money.normalize(price);
    }

    /**
     * Looks the category up by id instead of building one from the DTO.
     *
     * This used to be {@code Mapper.toProductType(dto)}, which returns a detached
     * ProductType with no id - so every save inserted a fresh duplicate category
     * row. Edit one product three times and the shop has three "Tortas".
     *
     * @return null when the DTO carries no category, which is a legal state for a
     *         product; NotFoundException when it names one that does not exist.
     */
    private ProductType resolveProductType(ProductDTO productDTO) {
        if (productDTO.getProductTypeDTO() == null
                || productDTO.getProductTypeDTO().getIdProductTypeDTO() == null) {
            return null;
        }

        Long productTypeId = productDTO.getProductTypeDTO().getIdProductTypeDTO();
        return productTypeRepository.findById(productTypeId)
                .orElseThrow(() -> new NotFoundException("Product type not found with id: " + productTypeId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductDTO> findAllByProductsByType(Long productTypeId) {
        List<Product> products = productRepository.findAllByProductType_IdProductType(productTypeId);
        List<ProductDTO> productDTOs = new ArrayList<>();
        for (Product product : products) {
            productDTOs.add(Mapper.toProductDTO(product));
        }
        return productDTOs;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductDTO> findAllByPriceRange(BigDecimal minPrice, BigDecimal maxPrice) {
        List<Product> products = productRepository.findByProdPriceBetweenOrderByProdPriceAsc(minPrice, maxPrice);
        List<ProductDTO> productDTOs = new ArrayList<>();
        for (Product product : products) {
            productDTOs.add(Mapper.toProductDTO(product));
        }
        return productDTOs;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductDTO> findAllByFilters(Long productTypeId, BigDecimal minPrice, BigDecimal maxPrice) {
        List<Product> products = productRepository.findAllByFilters(productTypeId, minPrice, maxPrice);
        List<ProductDTO> productDTOs = new ArrayList<>();
        for (Product product : products) {
            productDTOs.add(Mapper.toProductDTO(product));
        }
        return productDTOs;
    }
}
