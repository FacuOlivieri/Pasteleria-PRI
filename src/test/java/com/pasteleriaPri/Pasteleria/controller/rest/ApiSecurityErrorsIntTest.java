package com.pasteleriaPri.Pasteleria.controller.rest;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.dto.CartDTO;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** 401 and 403 of the API come from the security chain as the single JSON error (spec 004, RF-11, RF-14, RF-15, RF-20, RF-23). */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class ApiSecurityErrorsIntTest {

    private static final String ADMIN_PRODUCT = "/api/pasteleria/admin/product";
    private static final String LOGIN_MSG = "Inicia sesión para continuar.";
    private static final String ROLE_MSG = "No tienes permiso para realizar esta acción.";
    private static final String CSRF_MSG = "Tu sesión venció o la petición ya no es válida. Vuelve a intentarlo.";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private ProductRepository productRepo;

    private MockHttpServletResponse run(RequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse();
    }

    private void assertJsonError(MockHttpServletResponse r, int status, String error, String message, String path)
            throws Exception {
        assertThat(r.getStatus()).isEqualTo(status);
        assertThat(r.getRedirectedUrl()).isNull();
        assertThat(r.getForwardedUrl()).isNull();
        assertThat(r.getContentType()).isEqualTo(MediaType.APPLICATION_JSON_VALUE);
        String raw = r.getContentAsString(StandardCharsets.UTF_8);
        JsonNode json = objectMapper.readTree(raw);
        assertThat(json.get("status").asInt()).isEqualTo(status);
        assertThat(json.get("error").asString()).isEqualTo(error);
        assertThat(json.get("message").asString()).isEqualTo(message);
        assertThat(json.get("path").asString()).isEqualTo(path);
        assertThat(raw).doesNotContain("<html").doesNotContain("Exception").doesNotContain("org.springframework");
    }

    private Product saveProduct() {
        return productRepo.save(Product.builder().prodName("P-" + UUID.randomUUID()).prodPrice(new BigDecimal("10.00"))
                .prodDescription("d").build());
    }

    private MockHttpServletRequestBuilder createProduct() {
        return post(ADMIN_PRODUCT).with(TestAuth.admin())
                .param("prodNameDTO", "api-" + UUID.randomUUID()).param("prodPriceDTO", "5")
                .param("prodDescriptionDTO", "d");
    }

    private int quantity(MockHttpSession session, Product p) throws Exception {
        CartDTO cart = (CartDTO) mockMvc.perform(get("/pasteleria/cart").session(session))
                .andReturn().getModelAndView().getModel().get("cart");
        return cart.getItemsDTO().stream()
                .filter(i -> i.getProductDTO().getIdProductDTO().equals(p.getIdProduct()))
                .mapToInt(i -> i.getQuantityDTO()).sum();
    }

    @Test
    void guestOnTheAdminApiGets401JsonEvenWhenAskingForHtml() throws Exception {
        assertJsonError(run(get(ADMIN_PRODUCT)), 401, "Unauthorized", LOGIN_MSG, ADMIN_PRODUCT);
        assertJsonError(run(get(ADMIN_PRODUCT).accept(MediaType.TEXT_HTML)), 401, "Unauthorized", LOGIN_MSG,
                ADMIN_PRODUCT);
    }

    @Test
    void clientOnTheAdminApiGets403JsonAndKeepsTheSession() throws Exception {
        MockHttpSession session = new MockHttpSession();

        assertJsonError(run(get(ADMIN_PRODUCT).session(session).with(TestAuth.client())), 403, "Forbidden", ROLE_MSG,
                ADMIN_PRODUCT);

        assertThat(session.isInvalid()).isFalse();
    }

    @Test
    void adminWritingWithoutOrWithInvalidTokenGets403CsrfJsonAndNothingIsCreated() throws Exception {
        long before = productRepo.count();

        assertJsonError(run(createProduct()), 403, "Forbidden", CSRF_MSG, ADMIN_PRODUCT);
        assertJsonError(run(createProduct().with(csrf().useInvalidToken())), 403, "Forbidden", CSRF_MSG,
                ADMIN_PRODUCT);

        assertThat(productRepo.count()).isEqualTo(before);
    }

    @Test
    void cartWriteWithoutTokenGets403CsrfJsonAndTheCartDoesNotChange() throws Exception {
        Product p = saveProduct();
        String path = "/api/pasteleria/cart/items/" + p.getIdProduct() + "/increment";
        MockHttpSession session = new MockHttpSession();
        run(post(path).session(session).with(csrf().asHeader()));

        assertJsonError(run(post(path).session(session)), 403, "Forbidden", CSRF_MSG, path);

        assertThat(quantity(session, p)).isEqualTo(1);
    }

    @Test
    void theWebKeepsItsLoginRedirectAndItsForbiddenPage() throws Exception {
        MockHttpServletResponse guest = run(get("/pasteleria/admin"));
        assertThat(guest.getStatus()).isEqualTo(302);
        assertThat(guest.getRedirectedUrl()).startsWith("/pasteleria/login");

        MockHttpServletResponse client = run(get("/pasteleria/admin").with(TestAuth.client()));
        assertThat(client.getStatus()).isEqualTo(403);
        assertThat(client.getForwardedUrl()).isEqualTo("/pasteleria/error/forbidden");
    }
}
