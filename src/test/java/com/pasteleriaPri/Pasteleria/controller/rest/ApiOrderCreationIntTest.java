package com.pasteleriaPri.Pasteleria.controller.rest;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.dto.OrderLineRequestDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderRequestDTO;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.entity.Order;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Order creation checks over the API: 404 before 400, Spanish texts, nothing saved (spec 004, RF-29, RF-30, RF-18). */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class ApiOrderCreationIntTest {

    private static final String BASE = "/api/pasteleria";
    private static final String NO_LINES = "El pedido necesita al menos un producto.";
    private static final String NO_PRODUCT = "Cada línea del pedido necesita un producto.";
    private static final String BAD_QUANTITY = "La cantidad de cada producto debe ser al menos 1.";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ClientRepository clientRepo;
    @Autowired private OrderRepository orderRepo;
    @Autowired private ProductRepository productRepo;

    private Client admin;
    private Client ana;
    private Product product;

    @BeforeEach
    void setUp() {
        admin = saveAccount("admin", ClientRole.ADMIN);
        ana = saveAccount("ana", ClientRole.CLIENT);
        product = productRepo.save(Product.builder().prodName("Torta").prodPrice(new BigDecimal("100.00")).prodDescription("d").build());
    }

    private Client saveAccount(String name, ClientRole role) {
        return clientRepo.save(Client.builder().username(name).surname("S").address("A").city("C").phone("1")
                .email(name + "-" + UUID.randomUUID() + "@test.com").password("x").role(role).build());
    }

    private MockHttpServletResponse create(Long clientId, OrderLineRequestDTO... lines) throws Exception {
        OrderRequestDTO request = OrderRequestDTO.builder().destinationAddressDTO("Calle 1").clientIdDTO(clientId)
                .recipientNameDTO("Ana").recipientEmailDTO("r@test.com").recipientPhoneDTO("1550")
                .productDetailsDTO(List.of(lines)).build();
        return send(objectMapper.writeValueAsString(request));
    }

    private MockHttpServletResponse send(String json) throws Exception {
        return mockMvc.perform(post(BASE + "/order/create").contentType(MediaType.APPLICATION_JSON)
                        .characterEncoding(StandardCharsets.UTF_8).content(json)
                        .with(csrf().asHeader()).with(TestAuth.asClient(admin)))
                .andReturn().getResponse();
    }

    private OrderLineRequestDTO line(Long productId, Integer quantity) {
        return OrderLineRequestDTO.builder().productIdDTO(productId).quantityDTO(quantity).build();
    }

    private MockHttpServletResponse getAsAdmin(String path) throws Exception {
        return mockMvc.perform(get(BASE + path).with(TestAuth.asClient(admin))).andReturn().getResponse();
    }

    private JsonNode json(MockHttpServletResponse r) throws Exception {
        return objectMapper.readTree(r.getContentAsString(StandardCharsets.UTF_8));
    }

    private void assertRejected(MockHttpServletResponse r, int status, String message, long ordersBefore) throws Exception {
        assertThat(r.getStatus()).isEqualTo(status);
        assertThat(json(r).path("message").asString()).isEqualTo(message);
        assertThat(json(r).path("status").asInt()).isEqualTo(status);
        assertThat(orderRepo.count()).isEqualTo(ordersBefore);
    }

    @Test
    void orderWithoutDeliveryDataIs400() throws Exception {
        long before = orderRepo.count();
        assertRejected(send("{\"productDetailsDTO\":[{\"productIdDTO\":" + product.getIdProduct()
                + ",\"quantityDTO\":1}]}"), 400, "El nombre de quien recibe es obligatorio.", before);
    }

    @Test
    void missingProductIs404AndNothingIsCreated() throws Exception {
        long before = orderRepo.count();
        assertRejected(create(null, line(999999L, 1)), 404, ApiErrorMapper.NOT_FOUND, before);
    }

    @Test
    void emptyLinesIs400() throws Exception {
        long before = orderRepo.count();
        assertRejected(create(null), 400, NO_LINES, before);
    }

    @Test
    void zeroQuantityIs400() throws Exception {
        long before = orderRepo.count();
        assertRejected(create(null, line(product.getIdProduct(), 0)), 400, BAD_QUANTITY, before);
    }

    @Test
    void nullQuantityIs400() throws Exception {
        long before = orderRepo.count();
        assertRejected(create(null, line(product.getIdProduct(), null)), 400, BAD_QUANTITY, before);
    }

    @Test
    void lineWithoutProductIs400() throws Exception {
        long before = orderRepo.count();
        assertRejected(create(null, line(null, 1)), 400, NO_PRODUCT, before);
    }

    @Test
    void nullLineInTheArrayIs400() throws Exception {
        long before = orderRepo.count();
        assertRejected(send("{\"productDetailsDTO\":[null],\"destinationAddressDTO\":\"Calle 1\"}"),
                400, NO_PRODUCT, before);
    }

    @Test
    void missingProductAndZeroQuantityTogetherIs404()throws Exception {
        long before = orderRepo.count();
        assertRejected(create(null, line(999999L, 0)), 404, ApiErrorMapper.NOT_FOUND, before);
    }

    @Test
    void adminWithMissingClientIs404() throws Exception {
        long before = orderRepo.count();
        assertRejected(create(999999L, line(product.getIdProduct(), 1)), 404, ApiErrorMapper.NOT_FOUND, before);
    }

    @Test
    void ordersOfAMissingClientIs404AndOfAClientWithoutOrdersIsEmpty() throws Exception {
        assertThat(getAsAdmin("/order/client/999999").getStatus()).isEqualTo(404);

        MockHttpServletResponse none = getAsAdmin("/order/client/" + ana.getIdClient());
        assertThat(none.getStatus()).isEqualTo(200);
        assertThat(json(none).size()).isZero();
    }

    @Test
    void listOfOrdersWithNoneIs200WithAnEmptyPage() throws Exception {
        orderRepo.deleteAll();
        assertPage(getAsAdmin("/order"), 1, 0, 0);
    }

    private void assertPage(MockHttpServletResponse r, int page, int totalPages, int totalOrders, Long... ids)
            throws Exception {
        assertThat(r.getStatus()).isEqualTo(200);
        JsonNode body = json(r);
        assertThat(body.propertyNames()).containsExactlyInAnyOrder("orders", "page", "totalPages", "totalOrders");
        assertThat(body.path("page").asInt()).isEqualTo(page);
        assertThat(body.path("totalPages").asInt()).isEqualTo(totalPages);
        assertThat(body.path("totalOrders").asInt()).isEqualTo(totalOrders);
        assertThat(body.path("orders").isArray()).isTrue();
        List<Long> found = new ArrayList<>();
        body.path("orders").forEach(order -> found.add(order.path("idOrderDTO").asLong()));
        assertThat(found).containsExactly(ids);
    }

    private Long saveOrder(LocalDate date) {
        Order order = new Order();
        order.setOrderDate(date);
        return orderRepo.save(order).getIdOrder();
    }

    @Test
    void listOfOrdersIsNewestFirstAndEmptyPastTheEnd() throws Exception {
        orderRepo.deleteAll();
        Long older = saveOrder(LocalDate.of(2026, 1, 1));
        Long newer = saveOrder(LocalDate.of(2026, 3, 1));
        Long middle = saveOrder(LocalDate.of(2026, 2, 1));

        assertPage(getAsAdmin("/order"), 1, 1, 3, newer, middle, older);
        assertPage(getAsAdmin("/order?page=2"), 2, 1, 3);
        assertPage(getAsAdmin("/order?page=2147483647"), Integer.MAX_VALUE, 1, 3);
        orderRepo.deleteAll(); // no rollback in this class, and these orders are incomplete
    }

    @Test
    void invalidPageIs400InTheUniqueFormat() throws Exception {
        MockHttpServletResponse zero = getAsAdmin("/order?page=0");
        assertThat(zero.getStatus()).isEqualTo(400);
        assertThat(json(zero).path("message").asString()).isEqualTo("El número de página debe ser al menos 1.");
        assertThat(json(zero).path("path").asString()).isEqualTo(BASE + "/order");

        MockHttpServletResponse text = getAsAdmin("/order?page=abc");
        assertThat(text.getStatus()).isEqualTo(400);
        assertThat(json(text).path("status").asInt()).isEqualTo(400);
    }

    @Test
    void listOfClientsWithNoneIs404InTheUniqueFormat() throws Exception {
        orderRepo.deleteAll();
        clientRepo.deleteAll();
        // Authenticate with a principal that no longer exists in the table: the list is still the admin's to read.
        MockHttpServletResponse r = getAsAdmin("/client");
        assertThat(r.getStatus()).isEqualTo(404);
        assertThat(json(r).path("message").asString()).isEqualTo(ApiErrorMapper.NOT_FOUND);
        assertThat(json(r).path("path").asString()).isEqualTo(BASE + "/client");
    }
}
