package com.pasteleriaPri.Pasteleria.controller.web;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.dto.CartDTO;
import com.pasteleriaPri.Pasteleria.dto.LoginFormDTO;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
public class LoginIntTest {

    private static final String PASSWORD = "Abcd1234!";
    private static final String LOGIN_ERROR = "El email o la contraseña no son correctos.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository productRepo;

    private String registerClient() throws Exception {
        String email = UUID.randomUUID() + "@test.com";
        mockMvc.perform(post("/pasteleria/client").with(csrf())
                .param("usernameDTO", "Ana").param("surnameDTO", "Perez")
                .param("addressDTO", "Calle 123").param("cityDTO", "Cordoba")
                .param("phoneDTO", "15500300").param("emailDTO", email)
                .param("passwordDTO", PASSWORD));
        return email;
    }

    private MvcResult login(MockHttpSession session, String email, String password, String origin) throws Exception {
        var request = post("/pasteleria/login").with(csrf()).session(session)
                .param("emailDTO", email).param("passwordDTO", password);
        if (origin != null) {
            request.param("origin", origin);
        }
        return mockMvc.perform(request).andReturn();
    }

    @Test
    void correctLoginRedirectsToHome() throws Exception {
        MvcResult result = login(new MockHttpSession(), registerClient(), PASSWORD, null);

        assertThat(result.getResponse().getStatus()).isEqualTo(302);
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/pasteleria");
    }

    @Test
    void bridgeKeepsLoggedClientVisibleInHeader() throws Exception {
        MockHttpSession session = new MockHttpSession();
        login(session, registerClient(), PASSWORD, null);

        String html = mockMvc.perform(get("/pasteleria").session(session))
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("Hola, Ana");
    }

    @Test
    void validOriginIsFollowed() throws Exception {
        MvcResult result = login(new MockHttpSession(), registerClient(), PASSWORD, "/pasteleria/checkout");

        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/pasteleria/checkout");
    }

    @Test
    void invalidOriginFallsBackToHome() throws Exception {
        MvcResult result = login(new MockHttpSession(), registerClient(), PASSWORD, "//otro");

        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/pasteleria");
    }

    @Test
    void sessionIdChangesAndCartSurvivesLogin() throws Exception {
        Product p1 = saveProduct("A");
        Product p2 = saveProduct("B");
        Product p3 = saveProduct("C");
        MockHttpSession session = new MockHttpSession();
        for (Product p : new Product[]{p1, p2, p3}) {
            mockMvc.perform(post("/api/pasteleria/cart/items/" + p.getIdProduct() + "/increment").with(csrf().asHeader())
                    .session(session)).andExpect(status().isOk());
        }
        String idBefore = session.getId();

        login(session, registerClient(), PASSWORD, null);

        assertThat(session.getId()).isNotEqualTo(idBefore);
        CartDTO cart = (CartDTO) mockMvc.perform(get("/pasteleria/cart").session(session))
                .andExpect(model().attributeExists("cart"))
                .andReturn().getModelAndView().getModel().get("cart");
        assertThat(cart.getItemsDTO()).hasSize(3);
    }

    @Test
    void wrongPasswordUnknownEmailBlanksAndLongPasswordGiveSameError() throws Exception {
        String email = registerClient();
        String unknown = UUID.randomUUID() + "@test.com";

        assertGenericError(email, "Wrong1234!");
        assertGenericError(unknown, PASSWORD);
        assertGenericError("", PASSWORD);
        assertGenericError(email, "");
        assertGenericError(email, "a".repeat(73));
    }

    @Test
    void failedLoginFlashesEmailButNeverThePassword() throws Exception {
        String email = registerClient();
        MockHttpSession session = new MockHttpSession();
        login(session, email, "Wrong1234!", null);

        MvcResult page = mockMvc.perform(get("/pasteleria/login").session(session)).andReturn();

        LoginFormDTO form = (LoginFormDTO) page.getModelAndView().getModel().get("loginFormDTO");
        assertThat(form.getEmailDTO()).isEqualTo(email);
        assertThat(form.getPasswordDTO()).isNull();
    }

    @Test
    void afterTwentyFailuresTheCorrectPasswordIsRejectedToo() throws Exception {
        String email = registerClient();
        for (int i = 0; i < 20; i++) {
            assertGenericError(email, "Wrong1234!");
        }

        assertGenericError(email, PASSWORD);
    }

    @Test
    void successfulLoginResetsTheFailureCount() throws Exception {
        String email = registerClient();
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < 19; i++) {
                assertGenericError(email, "Wrong1234!");
            }
            MvcResult result = login(new MockHttpSession(), email, PASSWORD, null);
            assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/pasteleria");
        }
    }

    private void assertGenericError(String email, String password) throws Exception {
        MockHttpSession session = new MockHttpSession();
        MvcResult result = login(session, email, password, null);

        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/pasteleria/login");
        mockMvc.perform(get("/pasteleria/login").session(session))
                .andExpect(model().attribute("loginError", LOGIN_ERROR));
    }

    private Product saveProduct(String name) {
        return productRepo.save(Product.builder().prodName(name).prodPrice(new BigDecimal("10.00")).prodDescription("d").build());
    }
}
