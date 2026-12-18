package com.pasteleriaPri.Pasteleria.controller.web;

import com.jayway.jsonpath.JsonPath;
import com.pasteleriaPri.Pasteleria.dto.ProductDTO;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Catalog price filter to the cent, web and API (spec 012, RF-15 and RF-16). */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
@Transactional
class ProductFilterIntTest {

    // The H2 database is shared with other test classes, so only these rows are asserted.
    private static final String PREFIX = "Filtro ";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository productRepository;

    @BeforeEach
    void seedCatalog() {
        save(PREFIX + "Caro", "10.50");
        save(PREFIX + "Justo", "0.30");
        save(PREFIX + "Debajo", "0.29");
        save(PREFIX + "Arriba", "0.31");
    }

    @ParameterizedTest
    @CsvSource({
            "0.3, 0.30, Justo",
            "0.30, 0.31, Justo|Arriba",
            "10.49, 10.5, Caro"
    })
    void limitsAreInclusiveToTheCent(String min, String max, String expected) throws Exception {
        String[] names = expected.split("\\|");

        assertThat(webCatalog("?minPrice=" + min + "&maxPrice=" + max)).containsExactly(names);
        String json = mockMvc.perform(get("/api/pasteleria/product/price").param("minPrice", min).param("maxPrice", max))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(seeded(JsonPath.read(json, "$[*].prodNameDTO"))).containsExactly(names);
    }

    @Test
    void filterInputsAcceptCents() throws Exception {
        // MockMvc skips browser validation, so the attribute is what has to be checked.
        String html = mockMvc.perform(get("/pasteleria/product")).andReturn().getResponse().getContentAsString();
        assertThat(html.split("step=\"0.01\"", -1)).hasSize(3);
    }

    @Test
    void eachLimitIsOptionalOnTheWeb() throws Exception {
        assertThat(webCatalog("")).containsExactly("Debajo", "Justo", "Arriba", "Caro");
        assertThat(webCatalog("?minPrice=0.31")).containsExactly("Arriba", "Caro");
        assertThat(webCatalog("?maxPrice=0.29")).containsExactly("Debajo");
    }

    @ParameterizedTest
    @CsvSource({
            "?minPrice=0.3&maxPrice=0.30, /pasteleria/product?minPrice=0.3&maxPrice=0.30",
            "?minPrice=100, /pasteleria/product?minPrice=100",
            "?maxPrice=10.5, /pasteleria/product?maxPrice=10.5"
    })
    void returnUrlKeepsTheLimitsAsTyped(String query, String returnUrl) throws Exception {
        mockMvc.perform(get("/pasteleria/product" + query))
                .andExpect(model().attribute("returnUrl", returnUrl));
    }

    @ParameterizedTest
    @CsvSource({
            "-1e999999999, 1e999999999, Debajo|Justo|Arriba|Caro",
            "1e-999999999, 0.29, Debajo",
            "-1e999999999, 1e-999999999, ''"
    })
    void extremeExponentsFilterLikeTheirExactValue(String min, String max, String expected) throws Exception {
        String[] names = expected.isEmpty() ? new String[0] : expected.split("\\|");

        assertThat(webCatalog("?minPrice=" + min + "&maxPrice=" + max)).containsExactly(names);
        String json = mockMvc.perform(get("/api/pasteleria/product/price").param("minPrice", min).param("maxPrice", max))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(seeded(JsonPath.read(json, "$[*].prodNameDTO"))).containsExactly(names);
    }

    @SuppressWarnings("unchecked")
    private List<String> webCatalog(String query) throws Exception {
        List<ProductDTO> products = (List<ProductDTO>) mockMvc.perform(get("/pasteleria/product" + query))
                .andExpect(status().isOk())
                .andReturn().getModelAndView().getModel().get("products");
        return seeded(products.stream().map(ProductDTO::getProdNameDTO).toList());
    }

    private List<String> seeded(List<String> names) {
        return names.stream().filter(name -> name.startsWith(PREFIX)).map(name -> name.substring(PREFIX.length())).toList();
    }

    private void save(String name, String price) {
        Product product = new Product();
        product.setProdName(name);
        product.setProdPrice(new BigDecimal(price));
        productRepository.save(product);
    }
}
