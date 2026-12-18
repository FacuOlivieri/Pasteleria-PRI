package com.pasteleriaPri.Pasteleria.controller.rest;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderLineRequestDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderRequestDTO;
import com.pasteleriaPri.Pasteleria.entity.BoxSize;
import com.pasteleriaPri.Pasteleria.entity.BoxType;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.entity.Order;
import com.pasteleriaPri.Pasteleria.entity.OrderProductDetail;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.entity.ProductBox;
import com.pasteleriaPri.Pasteleria.entity.ProductType;
import com.pasteleriaPri.Pasteleria.helpers.ApiErrorMapper;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.repository.OrderRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductBoxRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductTypeRepository;
import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * The rejection order of RF-21, resource by resource (client, order, product, type, box):
 * 401 -> 403 role -> 403 CSRF -> 405/415 -> 400 unreadable -> 403 not yours -> 404 -> 400 data -> 409.
 * Every test names the step it proves. Steps that do not exist for a resource are skipped on purpose:
 * only client and order have an owner (step 6), and only client, order and the admin product form
 * validate data (step 8); nothing but a delete can answer 409 (step 9), and an order has no dependants.
 */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class ApiMatrixIntTest {

    private static final String BASE = "/api/pasteleria";
    private static final String JSON = "application/json";
    private static final String PASSWORD = "Abcd1234!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ClientRepository clientRepo;
    @Autowired private OrderRepository orderRepo;
    @Autowired private ProductRepository productRepo;
    @Autowired private ProductBoxRepository boxRepo;
    @Autowired private ProductTypeRepository typeRepo;

    private Client ana;      // CLIENT, owns nothing
    private Client beto;     // CLIENT, owns the order below
    private ProductType type;
    private Product product; // has a type, sits in a box and in an order line
    private ProductBox box;  // in the order
    private Order order;

    // Only what this test created is removed, children first (the DB is shared with other classes).
    private final List<Long> extraOrders = new ArrayList<>();
    private final List<Long> extraClients = new ArrayList<>();

    @BeforeEach
    void setUp() {
        ana = saveClient("ana");
        beto = saveClient("beto");
        type = new ProductType();
        type.setProductTypeName("T-" + UUID.randomUUID());
        type = typeRepo.save(type);
        product = productRepo.save(Product.builder().prodName("P-" + UUID.randomUUID()).prodPrice(new BigDecimal("10.00"))
                .prodDescription("d").productType(type).build());
        box = new ProductBox();
        box.setTotalPrice(new BigDecimal("10.00"));
        box.setBoxType(BoxType.mixed);
        box.setBoxSize(BoxSize.small);
        box.setProducts(new ArrayList<>(List.of(product)));
        box = boxRepo.save(box);
        order = new Order();
        order.setClient(beto);
        order.setDestinationAddress("Calle 1");
        order.setOrderDetails(new ArrayList<>());
        order.getOrderDetails().add(OrderProductDetail.builder().product(product).order(order)
                .quantity(1).unitPrice(new BigDecimal("10.00")).subtotal(new BigDecimal("10.00")).build());
        order.setProductBoxes(new ArrayList<>(List.of(box)));
        order = orderRepo.save(order);
    }

    @AfterEach
    void cleanUp() {
        extraOrders.forEach(id -> orderRepo.findById(id).ifPresent(orderRepo::delete));
        orderRepo.findById(order.getIdOrder()).ifPresent(orderRepo::delete);
        boxRepo.findById(box.getIdProductBox()).ifPresent(boxRepo::delete);
        productRepo.findById(product.getIdProduct()).ifPresent(productRepo::delete);
        typeRepo.findById(type.getIdProductType()).ifPresent(typeRepo::delete);
        extraClients.forEach(id -> clientRepo.findById(id).ifPresent(clientRepo::delete));
        clientRepo.findById(ana.getIdClient()).ifPresent(clientRepo::delete);
        clientRepo.findById(beto.getIdClient()).ifPresent(clientRepo::delete);
    }

    private Client saveClient(String name) {
        return clientRepo.save(Client.builder().username(name).surname("S").address("A").city("C").phone("1")
                .email(name + "-" + UUID.randomUUID() + "@test.com").password("x").role(ClientRole.CLIENT).build());
    }

    // ---------- helpers ----------

    private MockHttpServletResponse send(HttpMethod method, String path, RequestPostProcessor who,
                                         boolean token, String contentType, String body) throws Exception {
        MockHttpServletRequestBuilder request = request(method, BASE + path);
        if (who != null) {
            request.with(who);
        }
        if (token) {
            request.with(csrf().asHeader());
        }
        if (contentType != null) {
            request.contentType(contentType).characterEncoding(StandardCharsets.UTF_8).content(body);
        }
        return mockMvc.perform(request).andReturn().getResponse();
    }

    private MockHttpServletResponse send(HttpMethod method, String path, RequestPostProcessor who, boolean token)
            throws Exception {
        return send(method, path, who, token, null, null);
    }

    private JsonNode json(MockHttpServletResponse r) throws Exception {
        return objectMapper.readTree(r.getContentAsString(StandardCharsets.UTF_8));
    }

    /** Same status, JSON body in the single error format and, when given, that exact message. */
    private void assertRejected(MockHttpServletResponse r, int status, String message) throws Exception {
        assertThat(r.getStatus()).isEqualTo(status);
        assertThat(r.getContentType()).startsWith(JSON);
        JsonNode body = json(r);
        assertThat(body.path("status").asInt()).isEqualTo(status);
        assertThat(body.path("message").asString()).isNotBlank();
        if (message != null) {
            assertThat(body.path("message").asString()).isEqualTo(message);
        }
    }

    private String toJson(Object dto) {
        return objectMapper.writeValueAsString(dto);
    }

    private String clientJson(String email, String name) {
        return toJson(ClientDTO.builder().usernameDTO(name).surnameDTO("S").addressDTO("A").cityDTO("C")
                .phoneDTO("1").emailDTO(email).passwordDTO(PASSWORD).build());
    }

    private String orderJson(Long clientId, List<OrderLineRequestDTO> lines) {
        return toJson(OrderRequestDTO.builder().destinationAddressDTO("Calle 1").clientIdDTO(clientId)
                .recipientNameDTO("Ana").recipientEmailDTO("r@test.com").recipientPhoneDTO("1550")
                .productDetailsDTO(lines).build());
    }

    private OrderLineRequestDTO line(Long productId, Integer quantity) {
        return OrderLineRequestDTO.builder().productIdDTO(productId).quantityDTO(quantity).build();
    }

    /** One ADMIN-only write per resource; none of them is ever executed by the role/CSRF steps. */
    private List<String> adminOnlyDeletes() {
        return List.of("/client/" + beto.getIdClient(), "/order/" + order.getIdOrder(),
                "/product/" + product.getIdProduct(), "/productType/" + type.getIdProductType(),
                "/productBox/" + box.getIdProductBox());
    }

    private List<String> createRoutes() {
        return List.of("/client/create", "/order/create", "/product/create", "/productType/create",
                "/productBox/create");
    }

    private List<String> getByIdRoutes(String id) {
        return List.of("/client/" + id, "/order/" + id, "/product/" + id, "/productType/" + id,
                "/productBox/" + id);
    }

    private void assertNothingWasDeleted() {
        assertThat(clientRepo.existsById(beto.getIdClient())).isTrue();
        assertThat(orderRepo.existsById(order.getIdOrder())).isTrue();
        assertThat(productRepo.existsById(product.getIdProduct())).isTrue();
        assertThat(typeRepo.existsById(type.getIdProductType())).isTrue();
        assertThat(boxRepo.existsById(box.getIdProductBox())).isTrue();
    }

    // ---------- step 1: 401 ----------

    @Test
    void step1_guestOnAnAdminWriteIs401WithOrWithoutToken() throws Exception {
        for (String path : adminOnlyDeletes()) {
            assertRejected(send(HttpMethod.DELETE, path, null, false), 401, ApiErrorMapper.UNAUTHENTICATED);
            assertRejected(send(HttpMethod.DELETE, path, null, true), 401, ApiErrorMapper.UNAUTHENTICATED);
        }
        assertNothingWasDeleted();
    }

    @Test
    void step1_guestOnAReadOfOwnedDataIs401() throws Exception {
        assertRejected(send(HttpMethod.GET, "/client/" + ana.getIdClient(), null, false), 401, ApiErrorMapper.UNAUTHENTICATED);
        assertRejected(send(HttpMethod.GET, "/order/" + order.getIdOrder(), null, false), 401, ApiErrorMapper.UNAUTHENTICATED);
    }

    // ---------- step 2: 403 by role (before CSRF) ----------

    @Test
    void step2_ownAndForeignClientOnAnAdminWriteIs403RoleWithOrWithoutToken() throws Exception {
        for (RequestPostProcessor who : List.of(TestAuth.asClient(ana), TestAuth.asClient(beto))) {
            for (String path : adminOnlyDeletes()) {
                assertRejected(send(HttpMethod.DELETE, path, who, false), 403, ApiErrorMapper.FORBIDDEN);
                assertRejected(send(HttpMethod.DELETE, path, who, true), 403, ApiErrorMapper.FORBIDDEN);
            }
        }
        assertNothingWasDeleted();
    }

    // ---------- step 3: 403 by CSRF (role is fine) ----------

    @Test
    void step3_adminWriteWithoutTokenIs403Csrf() throws Exception {
        for (String path : adminOnlyDeletes()) {
            assertRejected(send(HttpMethod.DELETE, path, TestAuth.admin(), false), 403, ApiErrorMapper.CSRF_REJECTED);
        }
        for (String path : createRoutes()) {
            assertRejected(send(HttpMethod.POST, path, TestAuth.admin(), false, JSON, "{}"), 403, ApiErrorMapper.CSRF_REJECTED);
        }
        assertNothingWasDeleted();
    }

    @Test
    void step3_publicWriteOfAGuestWithoutTokenIs403Csrf() throws Exception {
        assertRejected(send(HttpMethod.POST, "/client/create", null, false, JSON, clientJson("x@test.com", "X")),
                403, ApiErrorMapper.CSRF_REJECTED);
        assertRejected(send(HttpMethod.POST, "/order/create", null, false, JSON,
                orderJson(null, List.of(line(product.getIdProduct(), 1)))), 403, ApiErrorMapper.CSRF_REJECTED);
    }

    // ---------- step 4: 405 / 415 (after role and CSRF) ----------

    @Test
    void step4_unmappedMethodIs405AndWinsOverABadId() throws Exception {
        // PATCH has no handler on any of these; "abc" would be a 400 if the method were mapped.
        for (String path : getByIdRoutes("abc")) {
            assertRejected(send(HttpMethod.PATCH, path, TestAuth.admin(), true), 405, ApiErrorMapper.METHOD_NOT_ALLOWED);
        }
    }

    @Test
    void step4_unsupportedContentTypeIs415() throws Exception {
        for (String path : createRoutes()) {
            assertRejected(send(HttpMethod.POST, path, TestAuth.admin(), true, "text/plain", "x"),
                    415, ApiErrorMapper.UNSUPPORTED_MEDIA_TYPE);
        }
    }

    @Test
    void step4_aWrongMethodDoesNotLeakPastTheTokenCheck() throws Exception {
        // Without token the CSRF 403 comes first; the 405 is only reached with it.
        assertRejected(send(HttpMethod.PATCH, "/product/1", TestAuth.admin(), false), 403, ApiErrorMapper.CSRF_REJECTED);
    }

    // ---------- step 5: 400 the request cannot be interpreted ----------

    @Test
    void step5_malformedJsonIs400() throws Exception {
        for (String path : createRoutes()) {
            assertRejected(send(HttpMethod.POST, path, TestAuth.admin(), true, JSON, "{ not json"),
                    400, ApiErrorMapper.NOT_READABLE);
        }
    }

    @Test
    void step5_nonNumericIdIs400() throws Exception {
        for (String path : getByIdRoutes("abc")) {
            assertRejected(send(HttpMethod.GET, path, TestAuth.admin(), false), 400, ApiErrorMapper.BAD_ID);
        }
    }

    @Test
    void step5_malformedJsonOnSomeoneElsesPutIs400BeforeForbidden() throws Exception {
        assertRejected(send(HttpMethod.PUT, "/client/" + beto.getIdClient(), TestAuth.asClient(ana), true, JSON, "{ not json"),
                400, ApiErrorMapper.NOT_READABLE);
    }

    // ---------- step 6: 403 someone else's resource (before 404) ----------

    @Test
    void step6_clientOnAnotherClientOrItsOrdersIs403() throws Exception {
        assertRejected(send(HttpMethod.GET, "/client/" + beto.getIdClient(), TestAuth.asClient(ana), false), 403, ApiErrorMapper.FORBIDDEN);
        assertRejected(send(HttpMethod.GET, "/order/client/" + beto.getIdClient(), TestAuth.asClient(ana), false), 403, ApiErrorMapper.FORBIDDEN);
        assertRejected(send(HttpMethod.PUT, "/client/" + beto.getIdClient(), TestAuth.asClient(ana), true, JSON,
                clientJson(beto.getEmail(), "Changed")), 403, ApiErrorMapper.FORBIDDEN);
        assertThat(clientRepo.findById(beto.getIdClient()).orElseThrow().getUsername()).isEqualTo("beto");
    }

    @Test
    void step6_aMissingClientIs403ForAClientNot404() throws Exception {
        // 403 wins over 404 so a CLIENT cannot learn which ids exist.
        assertRejected(send(HttpMethod.GET, "/client/999999", TestAuth.asClient(ana), false), 403, ApiErrorMapper.FORBIDDEN);
    }

    @Test
    void step6_ownClientPasses() throws Exception {
        assertThat(send(HttpMethod.GET, "/client/" + ana.getIdClient(), TestAuth.asClient(ana), false).getStatus()).isEqualTo(200);
        assertThat(send(HttpMethod.GET, "/order/client/" + beto.getIdClient(), TestAuth.asClient(beto), false).getStatus()).isEqualTo(200);
    }

    // ---------- step 7: 404 ----------

    @Test
    void step7_missingResourceIs404ForAdmin() throws Exception {
        for (String path : getByIdRoutes("999999")) {
            assertRejected(send(HttpMethod.GET, path, TestAuth.admin(), false), 404, ApiErrorMapper.NOT_FOUND);
        }
    }

    @Test
    void step7_updateOfAMissingResourceIs404() throws Exception {
        for (String path : List.of("/product/999999", "/productType/999999", "/productBox/999999")) {
            assertRejected(send(HttpMethod.PUT, path, TestAuth.admin(), true, JSON, "{}"), 404, ApiErrorMapper.NOT_FOUND);
        }
        assertRejected(send(HttpMethod.PUT, "/client/999999", TestAuth.admin(), true, JSON, clientJson("m@test.com", "M")),
                404, ApiErrorMapper.NOT_FOUND);
    }

    @Test
    void step7_someoneElsesOrderLooksLikeAMissingOneForAClient() throws Exception {
        assertRejected(send(HttpMethod.GET, "/order/" + order.getIdOrder(), TestAuth.asClient(ana), false), 404, ApiErrorMapper.NOT_FOUND);
    }

    @Test
    void step7_unknownProductInAnOrderIs404EvenWithABadQuantity() throws Exception {
        // 404 (product) comes before 400 (quantity 0).
        assertRejected(send(HttpMethod.POST, "/order/create", null, true, JSON,
                orderJson(null, List.of(line(999999L, 0)))), 404, ApiErrorMapper.NOT_FOUND);
    }

    // ---------- step 8: 400 invalid data (after the resource was found) ----------

    @Test
    void step8_clientWithMissingFieldsIs400() throws Exception {
        assertRejected(send(HttpMethod.POST, "/client/create", null, true, JSON, "{}"), 400, null);
    }

    @Test
    void step8_orderWithoutLinesOrWithQuantityZeroIs400() throws Exception {
        assertRejected(send(HttpMethod.POST, "/order/create", null, true, JSON, orderJson(null, List.of())),
                400, "El pedido necesita al menos un producto.");
        assertRejected(send(HttpMethod.POST, "/order/create", null, true, JSON,
                orderJson(null, List.of(line(product.getIdProduct(), 0)))),
                400, "La cantidad de cada producto debe ser al menos 1.");
    }

    @Test
    void step8_adminProductFormWithABadPriceIs400() throws Exception {
        MockHttpServletResponse r = mockMvc.perform(multipart(BASE + "/admin/product").with(TestAuth.admin())
                        .with(csrf().asHeader()).param("prodNameDTO", "P").param("prodPriceDTO", "abc")
                        .param("prodDescriptionDTO", "d"))
                .andReturn().getResponse();
        assertRejected(r, 400, ApiErrorMapper.BAD_PRODUCT);
    }

    @Test
    void step8_dataErrorWinsOverTheEmailConflict() throws Exception {
        // Another account's email AND a missing name: 400 first, nothing is overwritten.
        String body = toJson(ClientDTO.builder().surnameDTO("S").addressDTO("A").cityDTO("C").phoneDTO("1")
                .emailDTO(beto.getEmail()).build());
        assertRejected(send(HttpMethod.PUT, "/client/" + ana.getIdClient(), TestAuth.asClient(ana), true, JSON, body), 400, null);
    }

    // ---------- step 9: 409 ----------

    @Test
    void step9_duplicateEmailOnCreateAndOnUpdateIs409() throws Exception {
        assertRejected(send(HttpMethod.POST, "/client/create", null, true, JSON, clientJson(ana.getEmail(), "Dup")),
                409, "Ya existe una cuenta con ese email");
        assertRejected(send(HttpMethod.PUT, "/client/" + ana.getIdClient(), TestAuth.asClient(ana), true, JSON,
                clientJson(beto.getEmail(), "Ana")), 409, "Ya existe una cuenta con ese email");
    }

    @Test
    void step9_deletingAnythingWithDependantsIs409() throws Exception {
        assertRejected(send(HttpMethod.DELETE, "/client/" + beto.getIdClient(), TestAuth.admin(), true), 409, ApiErrorMapper.HAS_DEPENDENCIES);
        assertRejected(send(HttpMethod.DELETE, "/product/" + product.getIdProduct(), TestAuth.admin(), true), 409, ApiErrorMapper.HAS_DEPENDENCIES);
        assertRejected(send(HttpMethod.DELETE, "/productType/" + type.getIdProductType(), TestAuth.admin(), true), 409, ApiErrorMapper.HAS_DEPENDENCIES);
        assertRejected(send(HttpMethod.DELETE, "/productBox/" + box.getIdProductBox(), TestAuth.admin(), true), 409, ApiErrorMapper.HAS_DEPENDENCIES);
        assertNothingWasDeleted();
    }

    @Test
    void step9_aMissingResourceIs404NotConflict() throws Exception {
        for (String path : List.of("/client/999999", "/product/999999", "/productType/999999", "/productBox/999999")) {
            assertRejected(send(HttpMethod.DELETE, path, TestAuth.admin(), true), 404, ApiErrorMapper.NOT_FOUND);
        }
    }

    // ---------- the happy path of each actor, so the matrix is not only rejections ----------

    @Test
    void adminCreatesThroughEveryResourceWithToken() throws Exception {
        MockHttpServletResponse type = send(HttpMethod.POST, "/productType/create", TestAuth.admin(), true, JSON,
                "{\"productTypeNameDTO\":\"T-" + UUID.randomUUID() + "\"}");
        assertThat(type.getStatus()).isEqualTo(201);
        typeRepo.deleteById(json(type).path("idProductTypeDTO").asLong());

        MockHttpServletResponse created = send(HttpMethod.POST, "/client/create", null, true, JSON,
                clientJson(UUID.randomUUID() + "@test.com", "New"));
        assertThat(created.getStatus()).isEqualTo(201);
        extraClients.add(json(created).path("idClientDTO").asLong());

        MockHttpServletResponse ordered = send(HttpMethod.POST, "/order/create", TestAuth.asClient(ana), true, JSON,
                orderJson(null, List.of(line(product.getIdProduct(), 1))));
        assertThat(ordered.getStatus()).isEqualTo(201);
        extraOrders.add(json(ordered).path("idOrderDTO").asLong());
    }
}
