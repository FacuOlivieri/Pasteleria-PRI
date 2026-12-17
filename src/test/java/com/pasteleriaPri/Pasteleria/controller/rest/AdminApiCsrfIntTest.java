package com.pasteleriaPri.Pasteleria.controller.rest;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** Admin API write operations need a CSRF header token (RF-28). POST create is covered in CsrfIntTest. */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class AdminApiCsrfIntTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ProductRepository productRepo;

    private Product saveProduct() {
        return productRepo.save(Product.builder().prodName("P-" + UUID.randomUUID()).prodPrice(new BigDecimal("10.00"))
                .prodDescription("d").build());
    }

    private int status(org.springframework.test.web.servlet.RequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse().getStatus();
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder update(Product p, String name) {
        return put("/api/pasteleria/admin/product/" + p.getIdProduct()).with(TestAuth.admin())
                .param("prodNameDTO", name).param("prodPriceDTO", "7").param("prodDescriptionDTO", "d");
    }

    @Test
    void updateWithHeaderTokenWorks() throws Exception {
        Product p = saveProduct();

        assertThat(status(update(p, "changed").with(csrf().asHeader()))).isEqualTo(200);
        assertThat(productRepo.findById(p.getIdProduct()).orElseThrow().getProdName()).isEqualTo("changed");
    }

    @Test
    void updateWithoutOrWithInvalidTokenIsDeniedAndChangesNothing() throws Exception {
        Product p = saveProduct();

        assertThat(status(update(p, "changed"))).isEqualTo(403);
        assertThat(status(update(p, "changed").with(csrf().asHeader().useInvalidToken()))).isEqualTo(403);
        assertThat(productRepo.findById(p.getIdProduct()).orElseThrow().getProdName()).isEqualTo(p.getProdName());
    }

    @Test
    void deleteWithHeaderTokenWorks() throws Exception {
        Product p = saveProduct();

        assertThat(status(delete("/api/pasteleria/admin/product/" + p.getIdProduct())
                .with(TestAuth.admin()).with(csrf().asHeader()))).isEqualTo(204);
        assertThat(productRepo.existsById(p.getIdProduct())).isFalse();
    }

    @Test
    void deleteWithoutOrWithInvalidTokenIsDeniedAndKeepsTheProduct() throws Exception {
        Product p = saveProduct();
        String path = "/api/pasteleria/admin/product/" + p.getIdProduct();

        assertThat(status(delete(path).with(TestAuth.admin()))).isEqualTo(403);
        assertThat(status(delete(path).with(TestAuth.admin()).with(csrf().asHeader().useInvalidToken()))).isEqualTo(403);
        assertThat(productRepo.existsById(p.getIdProduct())).isTrue();
    }
}
