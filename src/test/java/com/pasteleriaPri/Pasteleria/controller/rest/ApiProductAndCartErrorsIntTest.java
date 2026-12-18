package com.pasteleriaPri.Pasteleria.controller.rest;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.exception.ImageStorageException;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import com.pasteleriaPri.Pasteleria.service.IFileStorageService;
import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.util.UUID;

import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Spanish 400s for product images, product binding and cart binding (spec 004 RF-32, RF-11). */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class ApiProductAndCartErrorsIntTest {

    private static final String PRODUCT = "/api/pasteleria/admin/product";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ProductRepository productRepo;
    @MockitoBean
    private IFileStorageService fileStorageService;

    private MockMultipartHttpServletRequestBuilder productWith(MockMultipartFile image) {
        MockMultipartHttpServletRequestBuilder request = multipart(PRODUCT);
        request.file(image).with(TestAuth.admin()).with(csrf().asHeader())
                .param("prodNameDTO", "Torta").param("prodPriceDTO", "10").param("prodDescriptionDTO", "d");
        return request;
    }

    @Test
    void nonImageUploadIs400WithTheImageText() throws Exception {
        MockMultipartFile txt = new MockMultipartFile("newImageFilesDTO", "a.txt", "text/plain", "x".getBytes());

        mockMvc.perform(productWith(txt))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("La imagen debe ser JPG o PNG.")));
    }

    @Test
    void failedStorageIs400WithTheStorageText() throws Exception {
        Mockito.when(fileStorageService.store(ArgumentMatchers.any())).thenThrow(new ImageStorageException("disk"));
        MockMultipartFile png = new MockMultipartFile("newImageFilesDTO", "a.png", "image/png", "x".getBytes());

        mockMvc.perform(productWith(png))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("No se pudo guardar la imagen.")));
    }

    @Test
    void notANumberPriceOnCreateIs400WithTheProductText() throws Exception {
        mockMvc.perform(post(PRODUCT).with(TestAuth.admin()).with(csrf().asHeader())
                        .param("prodNameDTO", "Torta").param("prodPriceDTO", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("Los datos del producto no son válidos.")));
    }

    @Test
    void notANumberPriceOnUpdateIs400WithTheProductText() throws Exception {
        Product p = productRepo.save(Product.builder().prodName("P-" + UUID.randomUUID()).prodPrice(new BigDecimal("10.00"))
                .prodDescription("d").build());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put(PRODUCT + "/" + p.getIdProduct()).with(TestAuth.admin()).with(csrf().asHeader())
                        .param("prodNameDTO", "Torta").param("prodPriceDTO", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("Los datos del producto no son válidos.")));
    }

    @Test
    void nonNumericProductIdOnTheCartIs400WithTheCartText() throws Exception {
        mockMvc.perform(post("/api/pasteleria/cart/items/abc/increment").with(csrf().asHeader()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("La petición del carrito no es válida.")));
    }

    @Test
    void incrementOfAMissingProductIsStill404() throws Exception {
        mockMvc.perform(post("/api/pasteleria/cart/items/999999/increment").with(csrf().asHeader()))
                .andExpect(status().isNotFound());
    }
}
