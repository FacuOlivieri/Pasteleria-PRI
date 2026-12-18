package com.pasteleriaPri.Pasteleria.controller.web;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;

/**
 * Who can open what (RF-1..RF-4, RF-6, RF-8..RF-10, RF-28, RF-31). Also proves that
 * @AutoConfigureMockMvc applies the real security filter chain (V1).
 */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
@Import(RoutePermissionsIntTest.UnlistedRoute.class)
public class RoutePermissionsIntTest {

    private static final String LOGIN = "/pasteleria/login";
    private static final String NOTICE = "Inicia sesión para continuar.";

    /** A route nobody listed in RouteAccess: it must be closed by default (RF-31). */
    @RestController
    static class UnlistedRoute {
        @GetMapping("/pasteleria/test-unlisted")
        String unlisted() {
            return "reached";
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ProductRepository productRepo;

    private MockHttpServletResponse get(String path, RequestPostProcessor who) throws Exception {
        var request = MockMvcRequestBuilders.get(path);
        if (who != null) {
            request.with(who);
        }
        return mockMvc.perform(request).andReturn().getResponse();
    }

    private static boolean isLoginRedirect(MockHttpServletResponse r) {
        return r.getStatus() == 302 && r.getRedirectedUrl() != null && r.getRedirectedUrl().startsWith(LOGIN);
    }

    // ---- RF-1, RF-2, RF-27: public routes are open to everybody ----

    @ParameterizedTest
    @ValueSource(strings = {"/", "/pasteleria", "/pasteleria/product", "/pasteleria/cart", "/pasteleria/checkout",
            "/pasteleria/checkout/confirmation", "/pasteleria/client/new", "/pasteleria/login",
            "/css/base.css", "/js/cart.js", "/images/chocotorta.webp", "/uploads/x.png", "/error",
            "/favicon.ico", "/api/pasteleria/product"})
    void publicRoutesAreNotBlockedForGuestClientNorAdmin(String path) throws Exception {
        for (RequestPostProcessor who : new RequestPostProcessor[]{null, TestAuth.client(), TestAuth.admin()}) {
            MockHttpServletResponse r = get(path, who);
            assertThat(isLoginRedirect(r)).as(path + " must not ask for login").isFalse();
            assertThat(r.getStatus()).as(path + " must not be forbidden").isNotEqualTo(403);
        }
    }

    @Test
    void homeAtRootAnswersAGuest() throws Exception {
        assertThat(get("/", null).getStatus()).isEqualTo(200);
    }

    // ---- RF-4, RF-6: everything not listed needs a session ----

    @ParameterizedTest
    @ValueSource(strings = {"/pasteleria/admin", "/pasteleria/admin/product", "/pasteleria/admin/xyz",
            "/pasteleria/inexistente", "/pasteleria/", "/otra-ruta", "/h2-console"})
    void guestOnProtectedRouteGoesToLoginWithNotice(String path) throws Exception {
        MvcResult result = mockMvc.perform(MockMvcRequestBuilders.get(path)).andReturn();

        assertThat(isLoginRedirect(result.getResponse())).as(path).isTrue();
        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        mockMvc.perform(MockMvcRequestBuilders.get(LOGIN).session(session)).andExpect(model().attribute("loginNotice", NOTICE));
    }

    @Test
    void guestReadRemembersTheRequestedRouteAsOrigin() throws Exception {
        MockHttpServletResponse r = get("/pasteleria/admin/order/5", null);

        assertThat(r.getRedirectedUrl()).isEqualTo(LOGIN + "?origin=%2Fpasteleria%2Fadmin%2Forder%2F5");
    }

    @Test
    void guestWriteToThePanelGoesToLoginWithoutOriginAndDoesNotRun() throws Exception {
        Product p = productRepo.save(Product.builder().prodName("Keep").prodPrice(new BigDecimal("10.00")).prodDescription("d").build());

        MockHttpServletResponse r = mockMvc.perform(post("/pasteleria/admin/product/" + p.getIdProduct() + "/delete"))
                .andReturn().getResponse();

        assertThat(r.getStatus()).isEqualTo(302);
        assertThat(r.getRedirectedUrl()).isEqualTo(LOGIN);
        assertThat(productRepo.existsById(p.getIdProduct())).isTrue();
    }

    @Test
    void unlistedRouteIsProtectedByDefault() throws Exception {
        assertThat(isLoginRedirect(get("/pasteleria/test-unlisted", null))).isTrue();
        MockHttpServletResponse r = get("/pasteleria/test-unlisted", TestAuth.client());
        assertThat(r.getStatus()).isEqualTo(200);
        assertThat(r.getContentAsString()).isEqualTo("reached");
    }

    // ---- RF-3, RF-8, RF-9, RF-10 ----

    @ParameterizedTest
    @ValueSource(strings = {"/pasteleria/admin", "/pasteleria/admin/product", "/pasteleria/admin/order",
            "/pasteleria/admin/coupon", "/pasteleria/admin/coupon/new"})
    void adminSeesThePanel(String path) throws Exception {
        assertThat(get(path, TestAuth.admin()).getStatus()).isEqualTo(200);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/pasteleria/admin", "/pasteleria/admin/product", "/pasteleria/admin/xyz"})
    void clientOnThePanelIsForbiddenEvenIfTheRouteDoesNotExist(String path) throws Exception {
        assertThat(get(path, TestAuth.client()).getStatus()).isEqualTo(403);
    }

    @Test
    void clientWriteToThePanelIsForbiddenAndDoesNotRun() throws Exception {
        Product p = productRepo.save(Product.builder().prodName("Keep2").prodPrice(new BigDecimal("10.00")).prodDescription("d").build());

        MockHttpServletResponse r = mockMvc.perform(post("/pasteleria/admin/product/" + p.getIdProduct() + "/delete")
                .with(TestAuth.client())).andReturn().getResponse();

        assertThat(r.getStatus()).isEqualTo(403);
        assertThat(productRepo.existsById(p.getIdProduct())).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/pasteleria/inexistente", "/otra-ruta", "/pasteleria/admin/xyz"})
    void authenticatedOnAMissingRouteSeesNotFoundExceptClientUnderAdmin(String path) throws Exception {
        boolean clientUnderAdmin = path.startsWith("/pasteleria/admin");
        assertThat(get(path, TestAuth.client()).getStatus()).isEqualTo(clientUnderAdmin ? 403 : 404);
        assertThat(get(path, TestAuth.admin()).getStatus()).isEqualTo(404);
    }

    // ---- RF-28: admin API answers with a status, never a redirect ----

    @Test
    void adminApiIsForbiddenForGuestAndClientAndOpenForAdmin() throws Exception {
        String path = "/api/pasteleria/admin/product";
        MockHttpServletResponse guest = get(path, null);
        assertThat(guest.getStatus()).isEqualTo(401);
        assertThat(guest.getRedirectedUrl()).isNull();
        assertThat(guest.getContentAsString()).contains("Inicia sesión para continuar.");
        assertThat(get(path, TestAuth.client()).getStatus()).isEqualTo(403);
        assertThat(get(path, TestAuth.admin()).getStatus()).isEqualTo(200);
        MockHttpServletResponse guestWrite = mockMvc.perform(post(path)).andReturn().getResponse();
        assertThat(guestWrite.getStatus()).isEqualTo(401);
    }
}
