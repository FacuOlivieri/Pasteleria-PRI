package com.pasteleriaPri.Pasteleria.controller.rest;

import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Price validation on both API doors, JSON and multipart (spec 012, RF-8 to RF-14). */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
@Transactional
class ApiProductPriceIntTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository productRepository;

    @ParameterizedTest
    @CsvSource({
            ", El precio es obligatorio.",
            "0, El precio debe ser mayor a 0.",
            "0.001, El precio no puede tener más de 2 decimales.",
            "100000000.00, 'El precio no puede superar $ 99.999.999,99.'"
    })
    void invalidPriceIsA400OnEveryWriteRoute(String price, String message) throws Exception {
        Product existing = savedProduct();
        long before = productRepository.count();
        String json = "{\"prodNameDTO\":\"Torta\",\"prodPriceDTO\":" + price + "}";
        if (price == null) {
            json = "{\"prodNameDTO\":\"Torta\"}";
        }
        String formPrice = price == null ? "" : price;

        expectPriceError(json(post("/api/pasteleria/product/create"), json), message);
        expectPriceError(json(put("/api/pasteleria/product/{id}", existing.getIdProduct()), json), message);
        expectPriceError(multipart("/api/pasteleria/admin/product")
                .param("prodNameDTO", "Torta").param("prodPriceDTO", formPrice), message);
        expectPriceError(multipart(HttpMethod.PUT, "/api/pasteleria/admin/product/{id}", existing.getIdProduct())
                .param("prodNameDTO", "Torta").param("prodPriceDTO", formPrice), message);

        assertThat(productRepository.count()).isEqualTo(before);
        assertThat(productRepository.findById(existing.getIdProduct()).orElseThrow().getProdPrice())
                .isEqualByComparingTo("5.00");
    }

    @Test
    void validPriceIsReturnedWithTwoDecimals() throws Exception {
        mockMvc.perform(json(post("/api/pasteleria/product/create"),
                        "{\"prodNameDTO\":\"Torta\",\"prodPriceDTO\":10.5}")
                        .with(TestAuth.admin()).with(csrf().asHeader()))
                .andExpect(status().isCreated())
                .andExpect(content().string(containsString("\"prodPriceDTO\":10.50")));
    }

    private void expectPriceError(AbstractMockHttpServletRequestBuilder<?> request, String message) throws Exception {
        mockMvc.perform(request.with(TestAuth.admin()).with(csrf().asHeader()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value(message));
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private Product savedProduct() {
        Product product = new Product();
        product.setProdName("Existente");
        product.setProdPrice(new BigDecimal("5.00"));
        return productRepository.save(product);
    }
}
