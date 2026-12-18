package com.pasteleriaPri.Pasteleria.controller.rest;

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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Cart API +/- buttons need the CSRF header; a rejected request leaves the cart untouched (RF-19, RF-28, RF-29). */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class CartApiCsrfIntTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ProductRepository productRepo;

    private Product saveProduct() {
        return productRepo.save(Product.builder().prodName("P-" + UUID.randomUUID()).prodPrice(new BigDecimal("10.00"))
                .prodDescription("d").build());
    }

    private MockHttpServletRequestBuilder call(Product p, String action, MockHttpSession session) {
        return post("/api/pasteleria/cart/items/" + p.getIdProduct() + "/" + action).session(session);
    }

    private int status(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse().getStatus();
    }

    /** Quantity of the product in the session cart, 0 when absent. */
    private int quantity(MockHttpSession session, Product p) throws Exception {
        CartDTO cart = (CartDTO) mockMvc.perform(get("/pasteleria/cart").session(session))
                .andReturn().getModelAndView().getModel().get("cart");
        return cart.getItemsDTO().stream()
                .filter(i -> i.getProductDTO().getIdProductDTO().equals(p.getIdProduct()))
                .mapToInt(i -> i.getQuantityDTO()).sum();
    }

    @Test
    void incrementAndDecrementWithHeaderTokenWork() throws Exception {
        Product p = saveProduct();
        MockHttpSession session = new MockHttpSession();

        assertThat(status(call(p, "increment", session).with(csrf().asHeader()))).isEqualTo(200);
        assertThat(status(call(p, "increment", session).with(csrf().asHeader()))).isEqualTo(200);
        assertThat(status(call(p, "decrement", session).with(csrf().asHeader()))).isEqualTo(200);
        assertThat(quantity(session, p)).isEqualTo(1);
    }

    @Test
    void incrementAndDecrementWithoutOrWithInvalidTokenAreDeniedAndKeepTheCart() throws Exception {
        Product p = saveProduct();
        MockHttpSession session = new MockHttpSession();
        status(call(p, "increment", session).with(csrf().asHeader()));

        assertThat(status(call(p, "increment", session))).isEqualTo(403);
        assertThat(status(call(p, "decrement", session))).isEqualTo(403);
        assertThat(status(call(p, "decrement", session).with(csrf().asHeader().useInvalidToken()))).isEqualTo(403);

        assertThat(quantity(session, p)).isEqualTo(1);
    }

    @Test
    void expiredSessionIsDeniedAndTheCartDoesNotChange() throws Exception {
        Product p = saveProduct();
        MockHttpSession session = new MockHttpSession();
        status(call(p, "increment", session).with(csrf().asHeader()));
        // A token minted for the live session; after expiry the server no longer knows it.
        MockHttpSession expired = new MockHttpSession();
        expired.invalidate();

        assertThat(status(post("/api/pasteleria/cart/items/" + p.getIdProduct() + "/increment")
                .session(expired).with(csrf().asHeader().useInvalidToken()))).isEqualTo(403);
        assertThat(quantity(session, p)).isEqualTo(1);
    }
}
