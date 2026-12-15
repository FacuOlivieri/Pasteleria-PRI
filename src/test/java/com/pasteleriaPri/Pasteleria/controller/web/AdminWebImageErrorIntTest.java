package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** The admin panel keeps its own image message after the API got dedicated exceptions (RF-27). */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class AdminWebImageErrorIntTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void invalidImageReRendersTheFormWithTheWebMessage() throws Exception {
        MockMultipartFile txt = new MockMultipartFile("newImageFilesDTO", "a.txt", "text/plain", "x".getBytes());

        mockMvc.perform(multipart("/pasteleria/admin/product").file(txt).with(TestAuth.admin()).with(csrf())
                        .param("prodNameDTO", "Torta").param("prodPriceDTO", "10"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/product-form"))
                .andExpect(model().attribute("adminError", "Las imágenes deben ser archivos JPG o PNG."))
                .andExpect(content().string(containsString("Las imágenes deben ser archivos JPG o PNG.")));
    }
}
