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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * RF-30: an expired session is an anonymous visitor. The expiry is simulated by invalidating
 * the session of a logged-in client with a cart, then sending requests as the browser would
 * (the cookie now points to nothing).
 */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
public class SessionExpiryIntTest {

    private static final String PASSWORD = "Abcd1234!";
    private static final String NOTICE = "Inicia sesión para continuar.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository productRepo;

    /** A logged-in client with one item in the cart, whose session then expires. */
    private MockHttpSession expiredSession() throws Exception {
        String email = UUID.randomUUID() + "@test.com";
        mockMvc.perform(post("/pasteleria/client").with(csrf())
                .param("usernameDTO", "Ana").param("surnameDTO", "Perez")
                .param("addressDTO", "Calle 123").param("cityDTO", "Cordoba")
                .param("phoneDTO", "15500300").param("emailDTO", email)
                .param("passwordDTO", PASSWORD));
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(post("/pasteleria/login").with(csrf()).session(session)
                .param("emailDTO", email).param("passwordDTO", PASSWORD));
        Product p = productRepo.save(Product.builder().prodName("A").prodPrice(new BigDecimal("10.00")).prodDescription("d").build());
        mockMvc.perform(post("/api/pasteleria/cart/items/" + p.getIdProduct() + "/increment").with(csrf().asHeader()).session(session))
                .andExpect(status().isOk());
        session.invalidate();
        return session;
    }

    @Test
    void publicReadWorksAsGuestAfterExpiry() throws Exception {
        MockHttpSession expired = expiredSession();

        String html = mockMvc.perform(get("/pasteleria").session(expired)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).doesNotContain("Hola, Ana");
    }

    @Test
    void cartIsEmptyAfterExpiry() throws Exception {
        MockHttpSession expired = expiredSession();

        CartDTO cart = (CartDTO) mockMvc.perform(get("/pasteleria/cart").session(expired))
                .andExpect(status().isOk()).andReturn().getModelAndView().getModel().get("cart");

        assertThat(cart.getItemsDTO()).isEmpty();
    }

    @Test
    void protectedRouteGoesToLoginWithNoticeAfterExpiry() throws Exception {
        MockHttpSession expired = expiredSession();

        MvcResult result = mockMvc.perform(get("/pasteleria/admin").session(expired)).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(302);
        assertThat(result.getResponse().getRedirectedUrl()).startsWith("/pasteleria/login");
        MockHttpSession next = (MockHttpSession) result.getRequest().getSession(false);
        mockMvc.perform(get("/pasteleria/login").session(next)).andExpect(model().attribute("loginNotice", NOTICE));
    }

    @Test
    void checkoutIsPublicSoExpiredClientIsNotSentToLogin() throws Exception {
        MockHttpSession expired = expiredSession();

        MvcResult result = mockMvc.perform(get("/pasteleria/checkout").session(expired)).andReturn();

        // The cart is empty after the expiry, so checkout sends the guest back to the cart, not to the login.
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/pasteleria/cart");
    }

    @Test
    void logoutAfterExpiryStillWorks() throws Exception {
        MockHttpSession expired = expiredSession();

        MvcResult result = mockMvc.perform(post("/pasteleria/logout").session(expired)).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(302);
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/pasteleria");
    }
}
