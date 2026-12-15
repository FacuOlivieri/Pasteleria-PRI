package com.pasteleriaPri.Pasteleria.controller.rest;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.repository.OrderRepository;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Every write of the REST API needs a CSRF token; permissions win over CSRF (spec 004 T6, RF-19, RF-21..RF-23). */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class ApiCsrfIntTest {

    private static final String BASE = "/api/pasteleria";
    private static final String CSRF_MSG = "Tu sesión venció o la petición ya no es válida. Vuelve a intentarlo.";
    private static final String ROLE_MSG = "No tienes permiso para realizar esta acción.";
    private static final String LOGIN_MSG = "Inicia sesión para continuar.";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private ClientRepository clientRepo;
    @Autowired
    private OrderRepository orderRepo;
    @Autowired
    private ProductRepository productRepo;

    private MockHttpServletResponse run(RequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse();
    }

    private String json(MockHttpServletResponse r, String field) throws Exception {
        return objectMapper.readTree(r.getContentAsString(StandardCharsets.UTF_8)).get(field).asString();
    }

    private void assertCsrfDenied(MockHttpServletResponse r, String path) throws Exception {
        assertThat(r.getStatus()).isEqualTo(403);
        assertThat(r.getContentType()).isEqualTo(MediaType.APPLICATION_JSON_VALUE);
        JsonNode body = objectMapper.readTree(r.getContentAsString(StandardCharsets.UTF_8));
        assertThat(body.get("message").asString()).isEqualTo(CSRF_MSG);
        assertThat(body.get("path").asString()).isEqualTo(path);
        assertThat(r.getRedirectedUrl()).isNull();
        assertThat(r.getForwardedUrl()).isNull();
    }

    private void assertMessage(MockHttpServletResponse r, int status, String message) throws Exception {
        assertThat(r.getStatus()).isEqualTo(status);
        assertThat(json(r, "message")).isEqualTo(message);
    }

    private String readToken(MockHttpSession session) throws Exception {
        return json(run(get(BASE + "/csrf").session(session)), "token");
    }

    private String clientBody() throws Exception {
        return objectMapper.writeValueAsString(ClientDTO.builder().usernameDTO("Ana").surnameDTO("Perez")
                .addressDTO("Calle 123").cityDTO("Cordoba").phoneDTO("15500300")
                .emailDTO(UUID.randomUUID() + "@test.com").passwordDTO("Abcd1234!").build());
    }

    private MockHttpServletRequestBuilder createClient() throws Exception {
        return post(BASE + "/client/create").contentType(MediaType.APPLICATION_JSON).content(clientBody());
    }

    private MockHttpServletRequestBuilder createOrder() {
        return post(BASE + "/order/create").contentType(MediaType.APPLICATION_JSON).content("{}");
    }

    private MockHttpServletRequestBuilder createProduct() {
        return post(BASE + "/product/create").contentType(MediaType.APPLICATION_JSON).content("{}");
    }

    private void assertPublicWritesDenied(MockHttpServletRequestBuilder request, String path)
            throws Exception {
        long clients = clientRepo.count();
        long orders = orderRepo.count();

        assertCsrfDenied(run(request), path);

        assertThat(clientRepo.count()).isEqualTo(clients);
        assertThat(orderRepo.count()).isEqualTo(orders);
    }

    @Test
    void guestWithoutTokenIsDeniedOnPublicWrites() throws Exception {
        assertPublicWritesDenied(createClient(), BASE + "/client/create");
        assertPublicWritesDenied(createOrder(), BASE + "/order/create");
    }

    @Test
    void invalidTokenIsDeniedOnPublicWrites() throws Exception {
        assertPublicWritesDenied(createClient().with(csrf().useInvalidToken()), BASE + "/client/create");
        assertPublicWritesDenied(createOrder().with(csrf().useInvalidToken()), BASE + "/order/create");
    }

    @Test
    void tokenOfAnotherSessionIsDeniedOnPublicWrites() throws Exception {
        String foreign = readToken(new MockHttpSession());

        assertPublicWritesDenied(
                createClient().session(new MockHttpSession()).header("X-CSRF-TOKEN", foreign), BASE + "/client/create");
        assertPublicWritesDenied(
                createOrder().session(new MockHttpSession()).header("X-CSRF-TOKEN", foreign), BASE + "/order/create");
    }

    @Test
    void tokenWithoutTheSessionCookieIsDeniedOnPublicWrites() throws Exception {
        String token = readToken(new MockHttpSession());

        assertPublicWritesDenied(createClient().header("X-CSRF-TOKEN", token), BASE + "/client/create");
        assertPublicWritesDenied(createOrder().header("X-CSRF-TOKEN", token), BASE + "/order/create");
    }

    @Test
    void tokenFromTheEndpointWithTheSameSessionCreatesTheClient() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String token = readToken(session);
        long before = clientRepo.count();

        MockHttpServletResponse r = run(createClient().session(session).header("X-CSRF-TOKEN", token));

        assertThat(r.getStatus()).isEqualTo(201);
        assertThat(clientRepo.count()).isEqualTo(before + 1);
    }

    @Test
    void expiredSessionDeniesPublicWritesUntilANewTokenIsRequested() throws Exception {
        String oldToken = readToken(new MockHttpSession());
        MockHttpSession fresh = new MockHttpSession();

        assertCsrfDenied(run(createClient().session(fresh).header("X-CSRF-TOKEN", oldToken)), BASE + "/client/create");

        String newToken = readToken(fresh);
        assertThat(run(createClient().session(fresh).header("X-CSRF-TOKEN", newToken)).getStatus()).isEqualTo(201);
    }

    @Test
    void guestOnProtectedRouteGets401NotCsrf() throws Exception {
        long before = clientRepo.count();

        assertMessage(run(delete(BASE + "/client/1")), 401, LOGIN_MSG);

        assertThat(clientRepo.count()).isEqualTo(before);
    }

    @Test
    void clientOnAdminWriteGets403RoleWithAndWithoutToken() throws Exception {
        long before = productRepo.count();

        assertMessage(run(createProduct().with(TestAuth.client())), 403, ROLE_MSG);
        assertMessage(run(createProduct().with(TestAuth.client()).with(csrf().asHeader())), 403, ROLE_MSG);

        assertThat(productRepo.count()).isEqualTo(before);
    }

    @Test
    void adminWithoutTokenIsDeniedOnEveryWriteAndNothingChanges() throws Exception {
        Client saved = clientRepo.save(Client.builder().username("Del").surname("Me").address("x").city("y")
                .phone("1").email(UUID.randomUUID() + "@test.com").password("h").build());
        long products = productRepo.count();
        long orders = orderRepo.count();

        assertCsrfDenied(run(createProduct().with(TestAuth.admin())), BASE + "/product/create");
        assertCsrfDenied(run(delete(BASE + "/client/" + saved.getIdClient()).with(TestAuth.admin())),
                BASE + "/client/" + saved.getIdClient());
        assertCsrfDenied(run(patch(BASE + "/order/1/state").param("orderState", "PENDING").with(TestAuth.admin())),
                BASE + "/order/1/state");
        assertCsrfDenied(run(createOrder().with(TestAuth.admin())), BASE + "/order/create");

        assertThat(clientRepo.findById(saved.getIdClient())).isPresent();
        assertThat(productRepo.count()).isEqualTo(products);
        assertThat(orderRepo.count()).isEqualTo(orders);
    }

    @Test
    void unknownApiRoutePostFollowsCsrfThenNotFoundThenLogin() throws Exception {
        String path = BASE + "/no-existe";

        assertCsrfDenied(run(post(path).with(TestAuth.client())), path);
        MockHttpServletResponse withToken = run(post(path).with(TestAuth.client()).with(csrf().asHeader()));
        assertThat(withToken.getStatus()).isEqualTo(404);
        assertThat(withToken.getContentType()).isEqualTo(MediaType.APPLICATION_JSON_VALUE);
        assertMessage(run(post(path)), 401, LOGIN_MSG);
    }

    @Test
    void writesToTheTokenEndpointNeedATokenToo() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String token = readToken(session);

        assertCsrfDenied(run(post(BASE + "/csrf").session(session)), BASE + "/csrf");
        assertCsrfDenied(run(delete(BASE + "/csrf").session(session)), BASE + "/csrf");
        assertThat(run(delete(BASE + "/csrf").session(session).header("X-CSRF-TOKEN", token)).getStatus())
                .isEqualTo(405);
    }

    @Test
    void readsNeverAskForAToken() throws Exception {
        assertThat(run(get(BASE + "/product")).getStatus()).isEqualTo(200);
        assertThat(run(get(BASE + "/product").with(csrf().useInvalidToken())).getStatus()).isEqualTo(200);
        assertThat(run(get(BASE + "/csrf")).getStatus()).isEqualTo(200);
        assertThat(run(get(BASE + "/order").with(TestAuth.admin())).getStatus()).isEqualTo(200);
    }
}
