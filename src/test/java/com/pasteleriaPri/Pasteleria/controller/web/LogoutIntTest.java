package com.pasteleriaPri.Pasteleria.controller.web;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.dto.CartDTO;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
public class LogoutIntTest {

    private static final String PASSWORD = "Abcd1234!";
    private static final String LOGGED_OUT = "Cerraste sesión.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository productRepo;

    private MockHttpSession loggedInSession() throws Exception {
        String email = UUID.randomUUID() + "@test.com";
        mockMvc.perform(post("/pasteleria/client").with(csrf())
                .param("usernameDTO", "Ana").param("surnameDTO", "Perez")
                .param("addressDTO", "Calle 123").param("cityDTO", "Cordoba")
                .param("phoneDTO", "15500300").param("emailDTO", email)
                .param("passwordDTO", PASSWORD));
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(post("/pasteleria/login").with(csrf()).session(session)
                .param("emailDTO", email).param("passwordDTO", PASSWORD));
        return session;
    }

    private String homeHtml(MockHttpSession session) throws Exception {
        return mockMvc.perform(get("/pasteleria").session(session))
                .andReturn().getResponse().getContentAsString();
    }

    /** The session that holds the flash after the redirect (a new one when the old was invalidated). */
    private MockHttpSession sessionOf(MvcResult result) {
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    @Test
    void logoutInvalidatesSessionClearsCartAndFlashesMessageOnce() throws Exception {
        MockHttpSession session = loggedInSession();
        Product p = productRepo.save(Product.builder().prodName("A").prodPrice(new BigDecimal("10.00")).prodDescription("d").build());
        mockMvc.perform(post("/api/pasteleria/cart/items/" + p.getIdProduct() + "/increment").with(csrf().asHeader()).session(session))
                .andExpect(status().isOk());
        assertThat(homeHtml(session)).contains("Hola, Ana");

        MvcResult result = mockMvc.perform(post("/pasteleria/logout").session(session)).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(302);
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/pasteleria");
        assertThat(session.isInvalid()).isTrue();

        MockHttpSession next = sessionOf(result);
        assertThat(next).isNotNull();
        String first = homeHtml(next);
        assertThat(first).contains(LOGGED_OUT).doesNotContain("Hola, Ana");
        assertThat(homeHtml(next)).doesNotContain(LOGGED_OUT);

        CartDTO cart = (CartDTO) mockMvc.perform(get("/pasteleria/cart").session(next))
                .andReturn().getModelAndView().getModel().get("cart");
        assertThat(cart.getItemsDTO()).isEmpty();
    }

    @Test
    void guestWithoutSessionGoesHomeWithoutMessage() throws Exception {
        MvcResult result = mockMvc.perform(post("/pasteleria/logout")).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(302);
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/pasteleria");
        assertThat(homeHtmlAfter(result)).doesNotContain(LOGGED_OUT);
    }

    @Test
    void expiredSessionGoesHomeWithoutMessage() throws Exception {
        MockHttpSession session = loggedInSession();
        session.invalidate();

        MvcResult result = mockMvc.perform(post("/pasteleria/logout").session(session)).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(302);
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/pasteleria");
        assertThat(homeHtmlAfter(result)).doesNotContain(LOGGED_OUT);
    }

    @Test
    void getLogoutIsRejectedAndKeepsSession() throws Exception {
        MockHttpSession session = loggedInSession();

        mockMvc.perform(get("/pasteleria/logout").session(session)).andExpect(status().isMethodNotAllowed());

        assertThat(session.isInvalid()).isFalse();
        assertThat(homeHtml(session)).contains("Hola, Ana");
    }

    private String homeHtmlAfter(MvcResult result) throws Exception {
        MockHttpSession next = sessionOf(result);
        return mockMvc.perform(get("/pasteleria").session(next == null ? new MockHttpSession() : next))
                .andReturn().getResponse().getContentAsString();
    }
}
