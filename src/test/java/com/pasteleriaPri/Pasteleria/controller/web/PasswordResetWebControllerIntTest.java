package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.service.IEmailService;
import com.pasteleriaPri.Pasteleria.service.IPasswordResetService;
import com.pasteleriaPri.Pasteleria.support.SyncAsyncConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** Asking for a password reset link on the web (spec 010: RF-1, RF-2, RF-3, RNF-6). */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
@Import(SyncAsyncConfig.class)
class PasswordResetWebControllerIntTest {

    private static final String FORGOT = "/pasteleria/password/forgot";
    private static final String NEUTRAL_MESSAGE =
            "Si hay una cuenta con ese email, te enviamos un enlace para cambiar la contraseña.";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private IEmailService emailService;

    @MockitoSpyBean
    private IPasswordResetService passwordResetService;

    private String registerClient() throws Exception {
        String email = UUID.randomUUID() + "@test.com";
        mockMvc.perform(post("/pasteleria/client").with(csrf())
                .param("usernameDTO", "Ana").param("surnameDTO", "Perez")
                .param("addressDTO", "Calle 123").param("cityDTO", "Cordoba")
                .param("phoneDTO", "15500300").param("emailDTO", email)
                .param("passwordDTO", "Abcd1234!"));
        return email;
    }

    private String html(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString();
    }

    @Test
    void loginOffersTheForgottenPasswordLink() throws Exception {
        MvcResult result = mockMvc.perform(get("/pasteleria/login")).andReturn();

        assertThat(html(result)).contains("href=\"" + FORGOT + "\"", "¿Olvidaste tu contraseña?");
    }

    @Test
    void guestSeesTheEmailFormWithCsrfToken() throws Exception {
        MvcResult result = mockMvc.perform(get(FORGOT))
                .andExpect(status().isOk())
                .andExpect(view().name("client/forgot-password"))
                .andReturn();

        assertThat(html(result)).contains("action=\"" + FORGOT + "\"", "name=\"_csrf\"", "name=\"emailDTO\"");
    }

    @Test
    void sameAnswerWithAndWithoutAccount() throws Exception {
        String known = registerClient();
        String unknown = UUID.randomUUID() + "@test.com";

        MvcResult withAccount = mockMvc.perform(post(FORGOT).with(csrf()).param("emailDTO", known)).andReturn();
        MvcResult withoutAccount = mockMvc.perform(post(FORGOT).with(csrf()).param("emailDTO", unknown)).andReturn();

        for (MvcResult result : new MvcResult[]{withAccount, withoutAccount}) {
            assertThat(result.getResponse().getStatus()).isEqualTo(302);
            assertThat(result.getResponse().getRedirectedUrl()).isEqualTo(FORGOT);
            assertThat(html(mockMvc.perform(get(FORGOT).flashAttrs(result.getFlashMap())).andReturn()))
                    .contains(NEUTRAL_MESSAGE);
        }
        verify(emailService).sendPasswordReset(eq(known), anyString());
        verifyNoMoreInteractions(emailService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "sin-arroba", "con espacio@test.com"})
    void invalidEmailShowsTheFormWithAnError(String email) throws Exception {
        MvcResult result = mockMvc.perform(post(FORGOT).with(csrf()).param("emailDTO", email))
                .andExpect(status().isOk())
                .andExpect(view().name("client/forgot-password"))
                .andReturn();

        assertThat(html(result)).contains("Ingresa un email válido.").doesNotContain(NEUTRAL_MESSAGE);
        verify(passwordResetService, never()).requestReset(any());
    }

    @Test
    void postWithoutCsrfTokenIsRejected() throws Exception {
        mockMvc.perform(post(FORGOT).param("emailDTO", "ana@test.com"))
                .andExpect(status().isForbidden())
                .andExpect(forwardedUrl("/pasteleria/error/forbidden"));

        verify(passwordResetService, never()).requestReset(any());
    }
}
