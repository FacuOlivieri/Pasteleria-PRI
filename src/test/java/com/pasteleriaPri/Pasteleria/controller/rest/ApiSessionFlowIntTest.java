package com.pasteleriaPri.Pasteleria.controller.rest;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.dto.OrderLineRequestDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderRequestDTO;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.helpers.ApiErrorMapper;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.repository.OrderRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** One browser session works on the web and on the API, and a client without a browser can follow the same path (RF-25, RF-26). */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class ApiSessionFlowIntTest {

    private static final String BASE = "/api/pasteleria";
    private static final String PASSWORD = "Abcd1234!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ClientRepository clientRepo;
    @Autowired private OrderRepository orderRepo;
    @Autowired private ProductRepository productRepo;

    private Client ana;    // CLIENT with a real password
    private Client beto;   // CLIENT, someone else
    private Client boss;   // ADMIN with a real password
    private Product product;
    private final List<Long> orderIds = new ArrayList<>();
    private final List<Long> productIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        ana = saveAccount("ana", ClientRole.CLIENT);
        beto = saveAccount("beto", ClientRole.CLIENT);
        boss = saveAccount("boss", ClientRole.ADMIN);
        product = productRepo.save(Product.builder().prodName("P-" + UUID.randomUUID()).prodPrice(new BigDecimal("100.00"))
                .prodDescription("d").build());
        productIds.add(product.getIdProduct());
    }

    @AfterEach
    void cleanUp() {
        orderIds.forEach(id -> orderRepo.findById(id).ifPresent(orderRepo::delete));
        productIds.forEach(id -> productRepo.findById(id).ifPresent(productRepo::delete));
        List.of(ana, beto, boss).forEach(c -> clientRepo.findById(c.getIdClient()).ifPresent(clientRepo::delete));
    }

    private Client saveAccount(String name, ClientRole role) {
        return clientRepo.save(Client.builder().username(name).surname("S").address("A").city("C").phone("1")
                .email(name + "-" + UUID.randomUUID() + "@test.com").password(passwordEncoder.encode(PASSWORD))
                .role(role).build());
    }

    // ---------- helpers ----------

    private MockHttpServletResponse run(RequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse();
    }

    private JsonNode json(MockHttpServletResponse r) throws Exception {
        return objectMapper.readTree(r.getContentAsString(StandardCharsets.UTF_8));
    }

    private String readToken(MockHttpSession session) throws Exception {
        return json(run(get(BASE + "/csrf").session(session))).path("token").asString();
    }

    /** The real form login, the way the browser does it (token as a form parameter). */
    private MockHttpServletResponse formLogin(MockHttpSession session, Client who) throws Exception {
        return run(post("/pasteleria/login").with(csrf()).session(session)
                .param("emailDTO", who.getEmail()).param("passwordDTO", PASSWORD));
    }

    private MockHttpServletResponse createAdminProduct(MockHttpSession session, String token) throws Exception {
        var request = multipart(BASE + "/admin/product").session(session)
                .param("prodNameDTO", "P-" + UUID.randomUUID()).param("prodPriceDTO", "10")
                .param("prodDescriptionDTO", "d");
        if (token != null) {
            request.header("X-CSRF-TOKEN", token);
        }
        return run(request);
    }

    // ---------- (a) one session, web and API (RF-26) ----------

    @Test
    void theSessionOfTheFormLoginIsRecognisedByTheApiWithTheSameRoleAndPerson() throws Exception {
        MockHttpSession session = new MockHttpSession();

        MockHttpServletResponse login = formLogin(session, ana);
        assertThat(login.getStatus()).isEqualTo(302);

        // Same person: own record is readable, someone else's is not.
        MockHttpServletResponse own = run(get(BASE + "/client/" + ana.getIdClient()).session(session));
        assertThat(own.getStatus()).isEqualTo(200);
        assertThat(json(own).path("idClientDTO").asLong()).isEqualTo(ana.getIdClient());
        MockHttpServletResponse other = run(get(BASE + "/client/" + beto.getIdClient()).session(session));
        assertThat(other.getStatus()).isEqualTo(403);
        assertThat(json(other).path("message").asString()).isEqualTo(ApiErrorMapper.FORBIDDEN);

        // Same role: a CLIENT is not an ADMIN.
        assertThat(run(get(BASE + "/client").session(session)).getStatus()).isEqualTo(403);
    }

    @Test
    void anAdminSessionOfTheFormLoginOpensTheAdminApi() throws Exception {
        MockHttpSession session = new MockHttpSession();
        formLogin(session, boss);

        assertThat(run(get(BASE + "/client/" + beto.getIdClient()).session(session)).getStatus()).isEqualTo(200);
        assertThat(run(get(BASE + "/admin/product").session(session)).getStatus()).isEqualTo(200);
    }

    // ---------- (b) consumer without a browser: token -> login -> new token -> write ----------

    @Test
    void tokenThenLoginThenNewTokenThenAdminWrite() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String beforeLogin = readToken(session);

        MockHttpServletResponse login = run(post("/pasteleria/login").session(session)
                .header("X-CSRF-TOKEN", beforeLogin)
                .param("emailDTO", boss.getEmail()).param("passwordDTO", PASSWORD));
        assertThat(login.getStatus()).isEqualTo(302);

        // The login rotated the session: the token read before it no longer works...
        MockHttpServletResponse stale = createAdminProduct(session, beforeLogin);
        assertThat(stale.getStatus()).isEqualTo(403);
        assertThat(json(stale).path("message").asString()).isEqualTo(ApiErrorMapper.CSRF_REJECTED);

        // ...one read after it does, and the admin write succeeds.
        MockHttpServletResponse created = createAdminProduct(session, readToken(session));
        assertThat(created.getStatus()).isEqualTo(201);
        productIds.add(json(created).path("idProductDTO").asLong());

        // Same session, no token: CSRF 403.
        MockHttpServletResponse noToken = createAdminProduct(session, null);
        assertThat(noToken.getStatus()).isEqualTo(403);
        assertThat(json(noToken).path("message").asString()).isEqualTo(ApiErrorMapper.CSRF_REJECTED);
    }

    // ---------- (c) guest: token -> order ----------

    @Test
    void guestTokenThenOrderCreatesAGuestOrder() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String token = readToken(session);
        long before = orderRepo.count();

        MockHttpServletResponse created = run(post(BASE + "/order/create").session(session)
                .header("X-CSRF-TOKEN", token).contentType("application/json").characterEncoding(StandardCharsets.UTF_8)
                .content(objectMapper.writeValueAsString(OrderRequestDTO.builder().destinationAddressDTO("Calle 1")
                        .recipientNameDTO("Ana").recipientEmailDTO("r@test.com").recipientPhoneDTO("1550")
                        .productDetailsDTO(List.of(OrderLineRequestDTO.builder()
                                .productIdDTO(product.getIdProduct()).quantityDTO(1).build()))
                        .build())));

        assertThat(created.getStatus()).isEqualTo(201);
        JsonNode body = json(created);
        orderIds.add(body.path("idOrderDTO").asLong());
        assertThat(body.path("clientDTO").isMissingNode() || body.path("clientDTO").isNull()).isTrue();
        assertThat(orderRepo.count()).isEqualTo(before + 1);
    }
}
