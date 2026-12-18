package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import com.pasteleriaPri.Pasteleria.support.TestAuth;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** Price validation on the admin form, end to end (spec 012, RF-8 to RF-14). */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class AdminWebPriceIntTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository productRepository;

    @ParameterizedTest
    @CsvSource({
            "'', El precio es obligatorio.",
            "0, El precio debe ser mayor a 0.",
            "1234.5678, El precio no puede tener más de 2 decimales.",
            "100000000.00, 'El precio no puede superar $ 99.999.999,99.'"
    })
    void invalidPriceReRendersTheFormKeepingTheInput(String price, String message) throws Exception {
        long before = productRepository.count();

        mockMvc.perform(multipart("/pasteleria/admin/product").with(TestAuth.admin()).with(csrf())
                        .param("prodNameDTO", "Torta rechazada").param("prodPriceDTO", price))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/product-form"))
                .andExpect(model().attribute("adminError", message))
                .andExpect(content().string(containsString(message)))
                .andExpect(content().string(containsString("value=\"Torta rechazada\"")))
                .andExpect(content().string(containsString("value=\"" + price + "\"")));

        assertThat(productRepository.count()).isEqualTo(before);
    }

    @Test
    @Transactional // rolls the created product back
    void validPriceRedirectsWithTheCreatedMessage() throws Exception {
        long before = productRepository.count();

        mockMvc.perform(multipart("/pasteleria/admin/product").with(TestAuth.admin()).with(csrf())
                        .param("prodNameDTO", "Torta válida").param("prodPriceDTO", "10.50"))
                .andExpect(redirectedUrl("/pasteleria/admin/product"))
                .andExpect(flash().attribute("adminMessage", "Producto creado."));

        assertThat(productRepository.count()).isEqualTo(before + 1);
    }
}
