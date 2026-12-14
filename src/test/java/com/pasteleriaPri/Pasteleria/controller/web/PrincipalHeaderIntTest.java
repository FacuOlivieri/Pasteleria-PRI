package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The header and the home redirect read the signed-in client from the security
 * principal (RF-15, RF-2), and a guest must resolve to a null parameter, not an error.
 */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
@Import(PrincipalHeaderIntTest.PrincipalProbe.class)
public class PrincipalHeaderIntTest {

    // Under a public GET route so a real guest can reach it.
    private static final String PROBE = "/pasteleria/product/test-principal";

    /** Echoes what @AuthenticationPrincipal ClientDTO resolves to. */
    @RestController
    static class PrincipalProbe {
        @GetMapping(PROBE)
        String probe(@AuthenticationPrincipal ClientDTO client) {
            return client == null ? "null" : client.getUsernameDTO();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    private MockHttpServletResponse get(String path, RequestPostProcessor who) throws Exception {
        var request = MockMvcRequestBuilders.get(path);
        if (who != null) {
            request.with(who);
        }
        return mockMvc.perform(request).andReturn().getResponse();
    }

    @Test
    void guestResolvesToNullPrincipalWithoutError() throws Exception {
        MockHttpServletResponse r = get(PROBE, null);

        assertThat(r.getStatus()).isEqualTo(200);
        assertThat(r.getContentAsString()).isEqualTo("null");
    }

    @Test
    void signedInClientResolvesToThePrincipal() throws Exception {
        assertThat(get(PROBE, TestAuth.client()).getContentAsString()).isEqualTo("Ana");
    }

    @Test
    void guestOnTheHomePageSeesLoginLinksAndNoGreeting() throws Exception {
        MockHttpServletResponse r = get("/pasteleria", null);

        assertThat(r.getStatus()).isEqualTo(200);
        assertThat(r.getContentAsString()).contains("Iniciar sesión").doesNotContain("nav__user");
    }

    @Test
    void adminOnTheHomePageIsSentToThePanel() throws Exception {
        MockHttpServletResponse r = get("/pasteleria", TestAuth.admin());

        assertThat(r.getStatus()).isEqualTo(302);
        assertThat(r.getRedirectedUrl()).isEqualTo("/pasteleria/admin");
    }

    @Test
    void clientOnTheHomePageSeesTheGreeting() throws Exception {
        MockHttpServletResponse r = get("/pasteleria", TestAuth.client());

        assertThat(r.getStatus()).isEqualTo(200);
        assertThat(r.getContentAsString()).contains("Hola, Ana").contains("Cerrar sesión");
    }

    @Test
    void clientSeesTheGreetingOnTheForbiddenPageToo() throws Exception {
        MockHttpServletResponse r = get("/pasteleria/error/forbidden", TestAuth.client());

        assertThat(r.getStatus()).isEqualTo(403);
        assertThat(r.getContentAsString()).contains("Hola, Ana");
    }

    @Test
    void adminHeaderHasOnlyLogout() throws Exception {
        String html = get("/pasteleria/admin/product", TestAuth.admin()).getContentAsString();

        assertThat(html).contains("Cerrar sesión").doesNotContain("nav__user").doesNotContain("Iniciar sesión");
    }
}
