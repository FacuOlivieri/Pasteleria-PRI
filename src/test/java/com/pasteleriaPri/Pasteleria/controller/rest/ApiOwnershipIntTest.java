package com.pasteleriaPri.Pasteleria.controller.rest;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderLineRequestDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderRequestDTO;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.helpers.ApiErrorMapper;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.repository.OrderRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class ApiOwnershipIntTest {

    private static final String BASE = "/api/pasteleria";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ClientRepository clientRepo;
    @Autowired private OrderRepository orderRepo;
    @Autowired private ProductRepository productRepo;

    private Client ana;      // CLIENT
    private Client beto;     // CLIENT
    private Client boss;     // ADMIN, saved for real
    private Product product;

    @BeforeEach
    void setUp() {
        ana = saveAccount("ana", ClientRole.CLIENT);
        beto = saveAccount("beto", ClientRole.CLIENT);
        boss = saveAccount("boss", ClientRole.ADMIN);
        product = productRepo.save(Product.builder().prodName("Torta").prodPrice(new BigDecimal("100.00")).prodDescription("d").build());
    }

    private Client saveAccount(String name, ClientRole role) {
        return clientRepo.save(Client.builder().username(name).surname("S").address("A").city("C").phone("1")
                .email(name + "-" + UUID.randomUUID() + "@test.com").password("x").role(role).build());
    }

    // ---------- helpers ----------

    private MockHttpServletResponse run(MockHttpServletRequestBuilder request, RequestPostProcessor who) throws Exception {
        if (who != null) {
            request.with(who);
        }
        return mockMvc.perform(request).andReturn().getResponse();
    }

    private MockHttpServletResponse getAs(String path, RequestPostProcessor who) throws Exception {
        return run(get(BASE + path), who);
    }

    private String body(MockHttpServletResponse r) throws Exception {
        return r.getContentAsString(StandardCharsets.UTF_8);
    }

    /** Status + body with the path erased: two rejections that must be indistinguishable. */
    private String fingerprint(MockHttpServletResponse r) throws Exception {
        return r.getStatus() + body(r).replaceAll("\"path\":\"[^\"]*\"", "\"path\":\"-\"");
    }

    private OrderRequestDTO orderRequest(Long clientId) {
        return OrderRequestDTO.builder().destinationAddressDTO("Calle 1").clientIdDTO(clientId)
                .recipientNameDTO("Ana").recipientEmailDTO("r@test.com").recipientPhoneDTO("1550")
                .productDetailsDTO(List.of(OrderLineRequestDTO.builder()
                        .productIdDTO(product.getIdProduct()).quantityDTO(1).build()))
                .build();
    }

    private MockHttpServletResponse createOrder(Long clientId, RequestPostProcessor who) throws Exception {
        return run(post(BASE + "/order/create").contentType(MediaType.APPLICATION_JSON)
                .characterEncoding(StandardCharsets.UTF_8)
                .content(objectMapper.writeValueAsString(orderRequest(clientId)))
                .with(csrf().asHeader()), who);
    }

    private JsonNode json(MockHttpServletResponse r) throws Exception {
        return objectMapper.readTree(body(r));
    }

    private long ownerOf(MockHttpServletResponse created) throws Exception {
        return json(created).path("clientDTO").path("idClientDTO").asLong(-1);
    }

    private long guestOrderId() throws Exception {
        return json(createOrder(null, null)).path("idOrderDTO").asLong();
    }

    private long orderOf(Client owner) throws Exception {
        return json(createOrder(owner.getIdClient(), TestAuth.asClient(owner))).path("idOrderDTO").asLong();
    }

    private MockHttpServletResponse putClient(Long id, String json, RequestPostProcessor who, boolean withToken) throws Exception {
        MockHttpServletRequestBuilder request = put(BASE + "/client/" + id)
                .contentType(MediaType.APPLICATION_JSON).characterEncoding(StandardCharsets.UTF_8).content(json);
        if (withToken) {
            request.with(csrf().asHeader());
        }
        return run(request, who);
    }

    private String clientJson(Client c) throws Exception {
        return objectMapper.writeValueAsString(ClientDTO.builder().usernameDTO("Changed").surnameDTO("S")
                .addressDTO("A").cityDTO("C").phoneDTO("1").emailDTO(c.getEmail()).build());
    }

    private void assertForbidden(MockHttpServletResponse r) throws Exception {
        assertThat(r.getStatus()).isEqualTo(403);
        assertThat(body(r)).contains(ApiErrorMapper.FORBIDDEN);
    }

    // ---------- client/{id} ----------

    @Test
    void clientReadsAndEditsItsOwnRecord() throws Exception {
        assertThat(getAs("/client/" + ana.getIdClient(), TestAuth.asClient(ana)).getStatus()).isEqualTo(200);
        assertThat(putClient(ana.getIdClient(), clientJson(ana), TestAuth.asClient(ana), true).getStatus()).isEqualTo(200);
        assertThat(clientRepo.findById(ana.getIdClient()).orElseThrow().getUsername()).isEqualTo("Changed");
    }

    @Test
    void clientOnAnotherExistingAndOnMissingClientGetsTheSameForbidden() throws Exception {
        MockHttpServletResponse existing = getAs("/client/" + beto.getIdClient(), TestAuth.asClient(ana));
        MockHttpServletResponse missing = getAs("/client/999999", TestAuth.asClient(ana));
        assertForbidden(existing);
        assertThat(fingerprint(existing)).isEqualTo(fingerprint(missing));

        MockHttpServletResponse putExisting = putClient(beto.getIdClient(), clientJson(beto), TestAuth.asClient(ana), true);
        MockHttpServletResponse putMissing = putClient(999999L, clientJson(beto), TestAuth.asClient(ana), true);
        assertForbidden(putExisting);
        assertThat(fingerprint(putExisting)).isEqualTo(fingerprint(putMissing));
        assertThat(clientRepo.findById(beto.getIdClient()).orElseThrow().getUsername()).isEqualTo("beto");
    }

    @Test
    void adminReadsAnyClientAndGets404ForMissingOne() throws Exception {
        assertThat(getAs("/client/" + beto.getIdClient(), TestAuth.asClient(boss)).getStatus()).isEqualTo(200);
        assertThat(getAs("/client/999999", TestAuth.asClient(boss)).getStatus()).isEqualTo(404);
    }

    // ---------- order/client/{clientId} and order/{id} ----------

    @Test
    void clientSeesItsOrdersByClientButNotAnothersAndAdminSeesAny() throws Exception {
        orderOf(ana);
        MockHttpServletResponse own = getAs("/order/client/" + ana.getIdClient(), TestAuth.asClient(ana));
        assertThat(own.getStatus()).isEqualTo(200);
        assertThat(json(own).size()).isEqualTo(1);

        assertForbidden(getAs("/order/client/" + beto.getIdClient(), TestAuth.asClient(ana)));
        assertThat(getAs("/order/client/" + ana.getIdClient(), TestAuth.asClient(boss)).getStatus()).isEqualTo(200);
        assertThat(getAs("/order/client/999999", TestAuth.asClient(boss)).getStatus()).isEqualTo(404);
    }

    @Test
    void clientGetsTheSame404ForAnotherOnesGuestOrMissingOrder() throws Exception {
        long others = orderOf(beto);
        long guest = guestOrderId();
        long own = orderOf(ana);

        assertThat(getAs("/order/" + own, TestAuth.asClient(ana)).getStatus()).isEqualTo(200);
        MockHttpServletResponse anotherOnes = getAs("/order/" + others, TestAuth.asClient(ana));
        assertThat(anotherOnes.getStatus()).isEqualTo(404);
        assertThat(fingerprint(anotherOnes)).isEqualTo(fingerprint(getAs("/order/" + guest, TestAuth.asClient(ana))));
        assertThat(fingerprint(anotherOnes)).isEqualTo(fingerprint(getAs("/order/999999", TestAuth.asClient(ana))));
    }

    @Test
    void adminSeesAnyOrderAndGets404ForMissingOne() throws Exception {
        assertThat(getAs("/order/" + orderOf(beto), TestAuth.asClient(boss)).getStatus()).isEqualTo(200);
        assertThat(getAs("/order/" + guestOrderId(), TestAuth.asClient(boss)).getStatus()).isEqualTo(200);
        assertThat(getAs("/order/999999", TestAuth.asClient(boss)).getStatus()).isEqualTo(404);
    }

    // ---------- POST order/create (RF-8 table) ----------

    @Test
    void guestWithoutClientCreatesAGuestOrder() throws Exception {
        MockHttpServletResponse r = createOrder(null, null);
        assertThat(r.getStatus()).isEqualTo(201);
        assertThat(ownerOf(r)).isEqualTo(-1);
    }

    @Test
    void guestWithExistingOrMissingClientGetsTheSameForbiddenAndNothingIsCreated() throws Exception {
        long before = orderRepo.count();
        MockHttpServletResponse existing = createOrder(ana.getIdClient(), null);
        MockHttpServletResponse missing = createOrder(999999L, null);
        assertForbidden(existing);
        assertThat(fingerprint(existing)).isEqualTo(fingerprint(missing));
        assertThat(orderRepo.count()).isEqualTo(before);
    }

    @Test
    void nullRoleAccountActsAsGuest() throws Exception {
        assertThat(ownerOf(createOrder(null, TestAuth.noRole()))).isEqualTo(-1);

        long before = orderRepo.count();
        assertForbidden(createOrder(ana.getIdClient(), TestAuth.noRole()));
        assertThat(orderRepo.count()).isEqualTo(before);
    }

    @Test
    void clientOrdersInItsOwnNameWithOrWithoutTheClient() throws Exception {
        assertThat(ownerOf(createOrder(null, TestAuth.asClient(ana)))).isEqualTo(ana.getIdClient());
        assertThat(ownerOf(createOrder(ana.getIdClient(), TestAuth.asClient(ana)))).isEqualTo(ana.getIdClient());
    }

    @Test
    void clientOrderingForAnotherExistingOrMissingClientGetsForbiddenAndNothingIsCreated() throws Exception {
        long before = orderRepo.count();
        assertForbidden(createOrder(beto.getIdClient(), TestAuth.asClient(ana)));
        assertForbidden(createOrder(999999L, TestAuth.asClient(ana)));
        assertThat(orderRepo.count()).isEqualTo(before);
    }

    @Test
    void adminWithoutClientOrdersInItsOwnName() throws Exception {
        MockHttpServletResponse r = createOrder(null, TestAuth.asClient(boss));
        assertThat(r.getStatus()).isEqualTo(201);
        assertThat(ownerOf(r)).isEqualTo(boss.getIdClient());
    }

    @Test
    void adminOrdersForTheIndicatedClientOrGets404() throws Exception {
        assertThat(ownerOf(createOrder(ana.getIdClient(), TestAuth.asClient(boss)))).isEqualTo(ana.getIdClient());

        long before = orderRepo.count();
        assertThat(createOrder(999999L, TestAuth.asClient(boss)).getStatus()).isEqualTo(404);
        assertThat(orderRepo.count()).isEqualTo(before);
    }

    // ---------- RF-21 rejection order ----------

    @Test
    void nonNumericIdIs400BeforeAnyOwnershipCheck() throws Exception {
        MockHttpServletResponse r = getAs("/client/abc", TestAuth.asClient(ana));
        assertThat(r.getStatus()).isEqualTo(400);
        assertThat(body(r)).contains(ApiErrorMapper.BAD_ID);
    }

    @Test
    void malformedJsonOnSomeoneElsesPutIs400BeforeForbidden() throws Exception {
        MockHttpServletResponse r = putClient(beto.getIdClient(), "{ not json", TestAuth.asClient(ana), true);
        assertThat(r.getStatus()).isEqualTo(400);
        assertThat(body(r)).contains(ApiErrorMapper.NOT_READABLE);
    }

    @Test
    void putOnSomeoneElseWithoutTokenIsCsrf403AndWithTokenIsOwnership403() throws Exception {
        MockHttpServletResponse noToken = putClient(beto.getIdClient(), clientJson(beto), TestAuth.asClient(ana), false);
        assertThat(noToken.getStatus()).isEqualTo(403);
        assertThat(body(noToken)).contains(ApiErrorMapper.CSRF_REJECTED);

        assertForbidden(putClient(beto.getIdClient(), clientJson(beto), TestAuth.asClient(ana), true));
    }
}
