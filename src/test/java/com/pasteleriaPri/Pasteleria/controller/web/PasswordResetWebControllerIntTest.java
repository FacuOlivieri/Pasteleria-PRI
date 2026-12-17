package com.pasteleriaPri.Pasteleria.controller.web;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.dto.CartDTO;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.helpers.ResetTokens;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import com.pasteleriaPri.Pasteleria.service.IEmailService;
import com.pasteleriaPri.Pasteleria.service.IPasswordResetService;
import com.pasteleriaPri.Pasteleria.support.SyncAsyncConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** Recovering a password on the web (spec 010: RF-1 to RF-3, RF-9 to RF-11, RF-13, RF-14, RF-17, RNF-6). */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
@Import(SyncAsyncConfig.class)
@ExtendWith(OutputCaptureExtension.class)
class PasswordResetWebControllerIntTest {

    private static final String FORGOT = "/pasteleria/password/forgot";
    private static final String NEUTRAL_MESSAGE =
            "Si hay una cuenta con ese email, te enviamos un enlace para cambiar la contraseña.";
    private static final String RESET = "/pasteleria/password/reset";
    private static final String INVALID_LINK = "Este enlace no es válido.";
    private static final String CHANGED = "/pasteleria/login?passwordChanged";
    private static final String OLD_PASSWORD = "Abcd1234!";
    private static final String NEW_PASSWORD = "Nueva5678#";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private IEmailService emailService;

    @MockitoSpyBean
    private IPasswordResetService passwordResetService;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private ProductRepository productRepository;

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

    // Stored straight in the database: asking through the web would use up the shared hourly limit.
    private String linkFor(String email, Instant requestedAt) {
        String token = ResetTokens.newToken();
        Long id = clientRepository.findByEmail(email).orElseThrow().getIdClient();
        assertThat(clientRepository.issueResetToken(id, ResetTokens.hash(token), requestedAt)).isEqualTo(1);
        return token;
    }

    private MockHttpServletRequestBuilder choose(String token, String password, String confirm) {
        return post(RESET).with(csrf()).param("token", token)
                .param("passwordDTO", password).param("confirmPasswordDTO", confirm);
    }

    private MockHttpServletRequestBuilder login(String email, String password) {
        return post("/pasteleria/login").with(csrf()).param("emailDTO", email).param("passwordDTO", password);
    }

    private void assertInvalidLink(MockHttpServletRequestBuilder request) throws Exception {
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(view().name("client/reset-password"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andReturn();

        assertThat(html(result)).contains(INVALID_LINK, "href=\"" + FORGOT + "\"")
                .doesNotContain("name=\"passwordDTO\"");
    }

    @Test
    void openingTheLinkTwiceShowsTheFormAndDoesNotSpendIt() throws Exception {
        String token = linkFor(registerClient(), Instant.now());

        for (int i = 0; i < 2; i++) {
            MvcResult result = mockMvc.perform(get(RESET).param("token", token))
                    .andExpect(status().isOk())
                    .andExpect(view().name("client/reset-password"))
                    .andExpect(header().string("Referrer-Policy", "no-referrer"))
                    .andReturn();
            assertThat(html(result)).contains("action=\"" + RESET + "\"", "name=\"_csrf\"",
                    "name=\"token\" value=\"" + token + "\"",
                    "name=\"passwordDTO\"", "name=\"confirmPasswordDTO\"");
        }
        assertThat(passwordResetService.isLinkValid(token)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "no-existe"})
    void unknownLinkShowsTheInvalidMessage(String token) throws Exception {
        assertInvalidLink(get(RESET).param("token", token));
        assertInvalidLink(choose(token, NEW_PASSWORD, NEW_PASSWORD));
    }

    @Test
    void missingTokenShowsTheInvalidMessage() throws Exception {
        assertInvalidLink(get(RESET));
        assertInvalidLink(post(RESET).with(csrf()));
    }

    @Test
    void expiredLinkShowsTheInvalidMessage() throws Exception {
        String token = linkFor(registerClient(), Instant.now().minus(Duration.ofMinutes(31)));

        assertInvalidLink(get(RESET).param("token", token));
        assertInvalidLink(choose(token, NEW_PASSWORD, NEW_PASSWORD));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "debil     | debil     | La contraseña debe tener al menos 8 caracteres",
            "Zzzz9999$ | Yyyy8888$ | Las contraseñas no coinciden."})
    void badPasswordShowsTheErrorAndKeepsTheLink(String password, String confirm, String error) throws Exception {
        String token = linkFor(registerClient(), Instant.now());

        MvcResult result = mockMvc.perform(choose(token, password, confirm))
                .andExpect(status().isOk())
                .andExpect(view().name("client/reset-password"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andReturn();

        assertThat(html(result)).contains(error, "name=\"token\" value=\"" + token + "\"")
                .doesNotContain("value=\"" + password + "\"", "value=\"" + confirm + "\"");
        assertThat(passwordResetService.isLinkValid(token)).isTrue();
    }

    @Test
    void afterTheChangeOnlyTheNewPasswordSignsIn(CapturedOutput output) throws Exception {
        String email = registerClient();
        String token = linkFor(email, Instant.now());

        mockMvc.perform(choose(token, NEW_PASSWORD, NEW_PASSWORD))
                .andExpect(redirectedUrl(CHANGED))
                .andExpect(unauthenticated());

        assertThat(html(mockMvc.perform(get(CHANGED)).andReturn())).contains("Tu contraseña se cambió.");
        assertThat(html(mockMvc.perform(get("/pasteleria/login")).andReturn()))
                .doesNotContain("Tu contraseña se cambió.");
        mockMvc.perform(login(email, OLD_PASSWORD)).andExpect(unauthenticated());
        mockMvc.perform(login(email, NEW_PASSWORD)).andExpect(authenticated());
        assertInvalidLink(get(RESET).param("token", token));
        assertThat(output).doesNotContain(token);
    }

    @Test
    void changingThePasswordSignsOutWhoeverWasSignedIn() throws Exception {
        // Signed in with one account, using the link of another one.
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(login(registerClient(), OLD_PASSWORD).session(session)).andExpect(authenticated());
        String token = linkFor(registerClient(), Instant.now());
        assertThat(html(mockMvc.perform(get(RESET).param("token", token).session(session)).andReturn()))
                .contains("Hola, Ana");

        mockMvc.perform(choose(token, NEW_PASSWORD, NEW_PASSWORD).session(session))
                .andExpect(redirectedUrl(CHANGED))
                .andExpect(unauthenticated());

        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void guestKeepsTheCart() throws Exception {
        Product product = productRepository.save(Product.builder()
                .prodName("P-" + UUID.randomUUID()).prodPrice(new BigDecimal("10.00")).prodDescription("d").build());
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(post("/pasteleria/cart/add").with(csrf()).session(session)
                .param("productId", product.getIdProduct().toString()));
        String token = linkFor(registerClient(), Instant.now());

        mockMvc.perform(choose(token, NEW_PASSWORD, NEW_PASSWORD).session(session))
                .andExpect(redirectedUrl(CHANGED));

        assertThat(session.isInvalid()).isFalse();
        CartDTO cart = (CartDTO) mockMvc.perform(get("/pasteleria/cart").session(session))
                .andReturn().getModelAndView().getModel().get("cart");
        assertThat(cart.getItemsDTO()).hasSize(1);
    }

    @Test
    void newPasswordWithoutCsrfTokenIsRejected() throws Exception {
        mockMvc.perform(post(RESET).param("token", "x")
                        .param("passwordDTO", NEW_PASSWORD).param("confirmPasswordDTO", NEW_PASSWORD))
                .andExpect(status().isForbidden())
                .andExpect(forwardedUrl("/pasteleria/error/forbidden"));

        verify(passwordResetService, never()).resetPassword(any(), any(), any());
    }
}
