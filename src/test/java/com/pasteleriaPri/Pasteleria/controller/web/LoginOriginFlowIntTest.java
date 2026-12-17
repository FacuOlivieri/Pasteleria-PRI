package com.pasteleriaPri.Pasteleria.controller.web;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static com.pasteleriaPri.Pasteleria.support.TestAuth.asClient;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
public class LoginOriginFlowIntTest {

    private static final String PASSWORD = "Abcd1234!";
    private static final String ORDER_ROUTE = "/pasteleria/admin/order/5";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ClientRepository clientRepo;

    @Autowired
    private PasswordEncoder encoder;

    @Autowired
    private ProductRepository productRepo;

    private Client saveAccount(ClientRole role) {
        return clientRepo.save(Client.builder().username("Cuenta").surname("Test").address("Calle 1")
                .city("Cordoba").phone("15500300").email(UUID.randomUUID() + "@test.com")
                .password(encoder.encode(PASSWORD)).role(role).build());
    }

    private MvcResult login(MockHttpSession session, String email, String origin) throws Exception {
        var request = post("/pasteleria/login").with(csrf()).session(session)
                .param("emailDTO", email).param("passwordDTO", PASSWORD);
        if (origin != null) {
            request.param("origin", origin);
        }
        return mockMvc.perform(request).andReturn();
    }

    @Test
    void authenticatedGetOfLoginRedirectsHome() throws Exception {
        mockMvc.perform(get("/pasteleria/login").with(asClient(saveAccount(ClientRole.CLIENT))))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/pasteleria"));
    }

    @Test
    void authenticatedPostOfLoginDoesNotSwitchAccount() throws Exception {
        Client current = saveAccount(ClientRole.CLIENT);
        Client other = saveAccount(ClientRole.CLIENT);
        MockHttpSession session = new MockHttpSession();

        // Real login first, so the session holds the account the filter must protect.
        login(session, current.getEmail(), null);
        MvcResult attempt = login(session, other.getEmail(), null);

        assertThat(attempt.getResponse().getStatus()).isEqualTo(302);
        assertThat(attempt.getResponse().getRedirectedUrl()).isEqualTo("/pasteleria");
        String html = mockMvc.perform(get("/pasteleria").session(session))
                .andReturn().getResponse().getContentAsString();
        assertThat(html).contains("Hola, Cuenta");
        // Only the first account is in the session: same id, not the second one.
        assertThat(attempt.getRequest().getSession().getAttribute("SPRING_SECURITY_CONTEXT").toString())
                .contains(current.getEmail()).doesNotContain(other.getEmail());
    }

    @Test
    void guestCheckoutHtmlLinksToLoginWithOrigin() throws Exception {
        MockHttpSession session = new MockHttpSession();
        Product product = productRepo.save(Product.builder().prodName("A").prodPrice(new BigDecimal("10.00")).prodDescription("d").build());
        mockMvc.perform(post("/api/pasteleria/cart/items/" + product.getIdProduct() + "/increment").with(csrf().asHeader()).session(session))
                .andExpect(status().isOk());

        String html = mockMvc.perform(get("/pasteleria/checkout").session(session))
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("href=\"/pasteleria/login?origin=%2Fpasteleria%2Fcheckout\"");
    }

    @Test
    void guestOnProtectedRouteGoesToLoginWithOriginAndFormKeepsIt() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(get(ORDER_ROUTE).session(session))
                .andExpect(redirectedUrl("/pasteleria/login?origin=%2Fpasteleria%2Fadmin%2Forder%2F5"));

        mockMvc.perform(get("/pasteleria/login").param("origin", ORDER_ROUTE).session(session))
                .andExpect(model().attribute("origin", ORDER_ROUTE));
        String html = mockMvc.perform(get("/pasteleria/login").param("origin", ORDER_ROUTE).session(session))
                .andReturn().getResponse().getContentAsString();
        assertThat(html).contains("name=\"origin\"").contains("value=\"" + ORDER_ROUTE + "\"");
    }

    @Test
    void loginFormHasNoOriginFieldWhenOriginIsInvalidOrMissing() throws Exception {
        String missing = mockMvc.perform(get("/pasteleria/login"))
                .andReturn().getResponse().getContentAsString();
        String invalid = mockMvc.perform(get("/pasteleria/login").param("origin", "//evil.com"))
                .andReturn().getResponse().getContentAsString();

        assertThat(missing).doesNotContain("name=\"origin\"");
        assertThat(invalid).doesNotContain("name=\"origin\"").doesNotContain("evil.com");
    }

    @Test
    void adminLoggingInWithOriginLandsOnThatRoute() throws Exception {
        MvcResult result = login(new MockHttpSession(), saveAccount(ClientRole.ADMIN).getEmail(), ORDER_ROUTE);

        assertThat(result.getResponse().getStatus()).isEqualTo(302);
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo(ORDER_ROUTE);
    }

    @Test
    void clientLoggingInWithAdminOriginIsRedirectedThenForbidden() throws Exception {
        MockHttpSession session = new MockHttpSession();
        MvcResult result = login(session, saveAccount(ClientRole.CLIENT).getEmail(), ORDER_ROUTE);

        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo(ORDER_ROUTE);
        mockMvc.perform(get(ORDER_ROUTE).session(session)).andExpect(status().isForbidden());
    }

    @Test
    void failedLoginKeepsValidOriginAndDropsInvalidOne() throws Exception {
        mockMvc.perform(post("/pasteleria/login").with(csrf()).param("emailDTO", "nobody@test.com")
                        .param("passwordDTO", PASSWORD).param("origin", ORDER_ROUTE))
                .andExpect(redirectedUrl("/pasteleria/login?origin=/pasteleria/admin/order/5"));
        mockMvc.perform(post("/pasteleria/login").with(csrf()).param("emailDTO", "nobody@test.com")
                        .param("passwordDTO", PASSWORD).param("origin", "//evil.com"))
                .andExpect(redirectedUrl("/pasteleria/login"));
    }
}
