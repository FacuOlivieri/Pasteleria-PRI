package com.pasteleriaPri.Pasteleria.service;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.dto.ProductDTO;
import com.pasteleriaPri.Pasteleria.dto.ProductTypeDTO;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.entity.ProductType;
import com.pasteleriaPri.Pasteleria.exception.HasDependenciesException;
import com.pasteleriaPri.Pasteleria.exception.InvalidPriceException;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import com.pasteleriaPri.Pasteleria.repository.OrderRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductBoxRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductTypeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Covers how a product gets its category, which was broken in two different ways
 * before the admin panel existed:
 *
 *  - save() went through Mapper.toProduct(), which does not map the category at
 *    all, so every product created through the service landed uncategorised.
 *  - update() built a ProductType from the DTO, producing a detached row with no
 *    id that Hibernate inserted as a brand new category on every single edit.
 */
@ExtendWith(MockitoExtension.class)
public class ProductServiceTest {

    @Mock
    private ProductRepository productRepoMock;

    @Mock
    private ProductTypeRepository productTypeRepoMock;

    @Mock
    private OrderRepository orderRepoMock;

    @Mock
    private ProductBoxRepository productBoxRepoMock;

    @InjectMocks
    private ProductService productService;

    @Test
    void deleteProductInAnOrderLineThrowsAndNeverDeletes() {
        when(productRepoMock.existsById(9L)).thenReturn(true);
        when(orderRepoMock.existsByOrderDetails_Product_IdProduct(9L)).thenReturn(true);

        assertThrows(HasDependenciesException.class, () -> productService.deleteById(9L));

        verify(productRepoMock, never()).deleteById(any());
        verify(productRepoMock, never()).delete(any());
    }

    @Test
    void deleteProductInsideABoxThrowsAndNeverDeletes() {
        when(productRepoMock.existsById(9L)).thenReturn(true);
        when(orderRepoMock.existsByOrderDetails_Product_IdProduct(9L)).thenReturn(false);
        when(productBoxRepoMock.existsByProducts_IdProduct(9L)).thenReturn(true);

        assertThrows(HasDependenciesException.class, () -> productService.deleteById(9L));

        verify(productRepoMock, never()).deleteById(any());
        verify(productRepoMock, never()).delete(any());
    }

    @Test
    void deleteProductWithoutDependenciesDeletes() {
        when(productRepoMock.existsById(9L)).thenReturn(true);
        when(orderRepoMock.existsByOrderDetails_Product_IdProduct(9L)).thenReturn(false);
        when(productBoxRepoMock.existsByProducts_IdProduct(9L)).thenReturn(false);

        productService.deleteById(9L);

        verify(productRepoMock).deleteById(9L);
    }

    @Test
    void deleteUnknownProductThrowsNotFound() {
        when(productRepoMock.existsById(9L)).thenReturn(false);

        assertThrows(NotFoundException.class, () -> productService.deleteById(9L));

        verify(productRepoMock, never()).deleteById(any());
    }

    @Captor
    private ArgumentCaptor<Product> productCaptor;

    @Test
    void saveAttachesTheCategoryLookedUpById() {
        ProductType cakes = productType(1L, "Tortas");
        when(productTypeRepoMock.findById(1L)).thenReturn(Optional.of(cakes));
        when(productRepoMock.save(any(Product.class))).thenAnswer(call -> call.getArgument(0));

        productService.save(dto("Torta Violeta", new BigDecimal("18500.00"), 1L));

        verify(productRepoMock).save(productCaptor.capture());
        // The exact row from the database, not a copy built from the DTO.
        assertSame(cakes, productCaptor.getValue().getProductType());
    }

    @Test
    void updateReusesTheExistingCategoryRowInsteadOfCreatingOne() {
        ProductType cupcakes = productType(2L, "Cupcakes");
        Product stored = Product.builder().idProduct(9L).prodName("Viejo").prodPrice(new BigDecimal("1.00")).build();

        when(productRepoMock.findById(9L)).thenReturn(Optional.of(stored));
        when(productTypeRepoMock.findById(2L)).thenReturn(Optional.of(cupcakes));
        when(productRepoMock.save(any(Product.class))).thenAnswer(call -> call.getArgument(0));

        productService.update(9L, dto("Nuevo nombre", new BigDecimal("2600.00"), 2L));

        verify(productRepoMock).save(productCaptor.capture());
        Product saved = productCaptor.getValue();

        assertSame(cupcakes, saved.getProductType());
        assertNotNull(saved.getProductType().getIdProductType(),
                "a category with no id is a category Hibernate will insert as a duplicate");
        assertEquals("Nuevo nombre", saved.getProdName());
        // Nothing here may create categories - only read them.
        verify(productTypeRepoMock, never()).save(any(ProductType.class));
    }

    /** A product with no category is legal; it just has none. */
    @Test
    void aProductWithoutACategoryIsSavedWithNull() {
        when(productRepoMock.save(any(Product.class))).thenAnswer(call -> call.getArgument(0));

        productService.save(dto("Sin categoria", new BigDecimal("100.00"), null));

        verify(productRepoMock).save(productCaptor.capture());
        assertNull(productCaptor.getValue().getProductType());
        verifyNoInteractions(productTypeRepoMock);
    }

    @Test
    void anUnknownCategoryIsRejected() {
        when(productTypeRepoMock.findById(99L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class,
                () -> productService.save(dto("Fantasma", new BigDecimal("100.00"), 99L)));

        verify(productRepoMock, never()).save(any(Product.class));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "-5", "10.001", "100000000.00"})
    void anInvalidPriceIsRejectedAndNothingIsSaved(BigDecimal price) {
        when(productRepoMock.findById(9L)).thenReturn(Optional.of(Product.builder().idProduct(9L).build()));

        assertThrows(InvalidPriceException.class,
                () -> productService.save(dto("Torta", price, null)));
        assertThrows(InvalidPriceException.class,
                () -> productService.update(9L, dto("Torta", price, null)));

        verify(productRepoMock, never()).save(any(Product.class));
    }

    @Test
    void savedAndUpdatedPricesHaveTwoDecimals() {
        Product stored = Product.builder().idProduct(9L).build();
        when(productRepoMock.findById(9L)).thenReturn(Optional.of(stored));

        productService.save(dto("Torta", new BigDecimal("10.500"), null));
        productService.update(9L, dto("Torta", new BigDecimal("10.5"), null));

        verify(productRepoMock, times(2)).save(productCaptor.capture());
        productCaptor.getAllValues().forEach(saved ->
                assertEquals(new BigDecimal("10.50"), saved.getProdPrice()));
    }

    @Test
    void theFiltersPassTheExactLimitsToTheRepository() {
        BigDecimal min = new BigDecimal("0.3");
        BigDecimal max = new BigDecimal("0.30");

        productService.findAllByPriceRange(min, max);
        productService.findAllByFilters(null, min, max);

        verify(productRepoMock).findByProdPriceBetweenOrderByProdPriceAsc(min, max);
        verify(productRepoMock).findAllByFilters(null, min, max);
    }

    /////////////////////////////////////// Métodos HELPERS  ///////////////////////////////////////

    private ProductDTO dto(String name, BigDecimal price, Long productTypeId) {
        return ProductDTO.builder()
                .prodNameDTO(name)
                .prodPriceDTO(price)
                .prodDescriptionDTO("Una descripcion")
                .imagesDTO(List.of("/images/croissant.svg"))
                .productTypeDTO(productTypeId != null
                        ? ProductTypeDTO.builder().idProductTypeDTO(productTypeId).build()
                        : null)
                .build();
    }

    private ProductType productType(Long id, String name) {
        ProductType productType = new ProductType();
        productType.setIdProductType(id);
        productType.setProductTypeName(name);
        return productType;
    }
}
