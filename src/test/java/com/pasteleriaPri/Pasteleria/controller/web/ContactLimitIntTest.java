package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.dto.ContactFormDTO;
import com.pasteleriaPri.Pasteleria.service.IEmailService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;

@SpringBootTest(properties = "app.contact.max-emails-per-hour=1")
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class ContactLimitIntTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private IEmailService emailService;

    @Test
    void messageOverTheHourlyLimitIsNotSentAndTheFormKeepsWhatWasTyped() throws Exception {
        mockMvc.perform(post("/pasteleria/contact").with(csrf()).param("senderNameDTO", "Ana"))
                .andExpect(flash().attributeExists("contactSuccess"));

        mockMvc.perform(post("/pasteleria/contact").with(csrf()).param("senderNameDTO", "Ana"))
                .andExpect(flash().attributeExists("contactError", "contactFormDTO"));

        verify(emailService, times(1)).sendContactMessage(any(ContactFormDTO.class));
    }
}
