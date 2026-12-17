package com.pasteleriaPri.Pasteleria.service;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.dto.AdminProductFormDTO;
import com.pasteleriaPri.Pasteleria.dto.ProductDTO;
import com.pasteleriaPri.Pasteleria.exception.InvalidPriceException;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import org.springframework.mock.web.MockMultipartFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * The admin service owns one decision (create or edit?) and one bit of cleanup
 * (blank image rows). Persistence belongs to ProductService and is mocked here.
 */
@ExtendWith(MockitoExtension.class)
public class AdminProductServiceTest {

    @Mock
    private IProductService productServiceMock;

    @Mock
    private IFileStorageService fileStorageServiceMock;

    @InjectMocks
    private AdminProductService adminProductService;

    @Captor
    private ArgumentCaptor<ProductDTO> productCaptor;

    @Test
    void aFormWithNoIdCreates() {
        adminProductService.save(form(null));

        verify(productServiceMock).save(any(ProductDTO.class));
        verify(productServiceMock, never()).update(any(), any());
    }

    @Test
    void aFormWithAnIdUpdatesThatProduct() {
        adminProductService.save(form(7L));

        verify(productServiceMock).update(eq(7L), any(ProductDTO.class));
        verify(productServiceMock, never()).save(any(ProductDTO.class));
    }

    /**
     * The form always renders at least one image input, so blanks come back on
     * every post. Saving them would put empty <img src=""> tags in the catalog.
     */
    @Test
    void blankImageRowsAreDropped() {
        AdminProductFormDTO form = form(null);
        form.setImagesDTO(Arrays.asList("/images/a.svg", "", "   ", "/images/b.svg", null));

        adminProductService.save(form);

        verify(productServiceMock).save(productCaptor.capture());
        assertEquals(List.of("/images/a.svg", "/images/b.svg"), productCaptor.getValue().getImagesDTO());
    }

    @Test
    void onlyTheCategoryIdTravelsToTheProductService() {
        adminProductService.save(form(null));

        verify(productServiceMock).save(productCaptor.capture());
        ProductDTO sent = productCaptor.getValue();

        assertEquals(3L, sent.getProductTypeDTO().getIdProductTypeDTO());
        // No name: ProductService resolves the row, and a name here would only
        // invite someone to build a category out of it again.
        assertNull(sent.getProductTypeDTO().getProductTypeNameDTO());
    }

    @Test
    void noCategorySelectedMeansNoCategory() {
        AdminProductFormDTO form = form(null);
        form.setProductTypeIdDTO(null);

        adminProductService.save(form);

        verify(productServiceMock).save(productCaptor.capture());
        assertNull(productCaptor.getValue().getProductTypeDTO());
    }

    @Test
    void editFormCarriesTheProductBack() {
        when(productServiceMock.findById(4L)).thenReturn(Optional.of(ProductDTO.builder()
                .idProductDTO(4L)
                .prodNameDTO("Torta Violeta")
                .prodPriceDTO(new BigDecimal("18500.00"))
                .imagesDTO(List.of("/images/a.svg"))
                .build()));

        AdminProductFormDTO form = adminProductService.editForm(4L);

        assertEquals(4L, form.getIdDTO());
        assertEquals("Torta Violeta", form.getProdNameDTO());
        assertEquals(List.of("/images/a.svg"), form.getImagesDTO());
    }

    /**
     * Rows are a read-only list of already-saved images now (no more typed-in
     * blank row) - a product with no photos has nothing to show.
     */
    @Test
    void editFormOfAProductWithNoImagesHasNoRows() {
        when(productServiceMock.findById(4L)).thenReturn(Optional.of(ProductDTO.builder()
                .idProductDTO(4L)
                .prodNameDTO("Macaron de Chocolate Blanco")
                .imagesDTO(List.of())
                .build()));

        assertEquals(0, adminProductService.editForm(4L).getImagesDTO().size());
    }

    @Test
    void anInvalidPriceStoresNoImageAndSavesNothing() {
        AdminProductFormDTO form = form(null);
        form.setProdPriceDTO(new BigDecimal("0"));
        form.setNewImageFilesDTO(List.of(new MockMultipartFile("newImageFilesDTO", "a.png", "image/png", new byte[]{1})));

        InvalidPriceException error = assertThrows(InvalidPriceException.class, () -> adminProductService.save(form));

        assertEquals("El precio debe ser mayor a 0.", error.getMessage());
        verifyNoInteractions(fileStorageServiceMock, productServiceMock);
    }

    @Test
    void anInvalidPriceOnAMissingProductIsNotFound() {
        AdminProductFormDTO form = form(99L);
        form.setProdPriceDTO(null);
        when(productServiceMock.findById(99L)).thenThrow(new NotFoundException("Product not found"));

        assertThrows(NotFoundException.class, () -> adminProductService.save(form));
    }

    /////////////////////////////////////// Métodos HELPERS  ///////////////////////////////////////

    private AdminProductFormDTO form(Long id) {
        return AdminProductFormDTO.builder()
                .idDTO(id)
                .prodNameDTO("Torta Violeta")
                .prodPriceDTO(new BigDecimal("18500.00"))
                .prodDescriptionDTO("Una descripcion")
                .productTypeIdDTO(3L)
                .imagesDTO(List.of("/images/croissant.svg"))
                .build();
    }
}
