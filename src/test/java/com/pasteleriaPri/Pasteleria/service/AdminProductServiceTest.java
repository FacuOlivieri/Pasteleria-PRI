package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.AdminProductFormDTO;
import com.pasteleriaPri.Pasteleria.dto.ProductDTO;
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
                .prodPriceDTO(18500.0)
                .imagesDTO(List.of("/images/a.svg"))
                .build()));

        AdminProductFormDTO form = adminProductService.editForm(4L);

        assertEquals(4L, form.getIdDTO());
        assertEquals("Torta Violeta", form.getProdNameDTO());
        assertEquals(List.of("/images/a.svg"), form.getImagesDTO());
    }

    /** A product with no photos still needs one empty row to type into. */
    @Test
    void editFormOfAProductWithNoImagesStillHasOneRow() {
        when(productServiceMock.findById(4L)).thenReturn(Optional.of(ProductDTO.builder()
                .idProductDTO(4L)
                .prodNameDTO("Macaron de Chocolate Blanco")
                .imagesDTO(List.of())
                .build()));

        assertEquals(1, adminProductService.editForm(4L).getImagesDTO().size());
    }

    /////////////////////////////////////// Métodos HELPERS  ///////////////////////////////////////

    private AdminProductFormDTO form(Long id) {
        return AdminProductFormDTO.builder()
                .idDTO(id)
                .prodNameDTO("Torta Violeta")
                .prodPriceDTO(18500.0)
                .prodDescriptionDTO("Una descripcion")
                .productTypeIdDTO(3L)
                .imagesDTO(List.of("/images/croissant.svg"))
                .build();
    }
}
