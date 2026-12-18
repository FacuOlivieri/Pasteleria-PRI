package com.pasteleriaPri.Pasteleria.controller.rest;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.entity.BoxSize;
import com.pasteleriaPri.Pasteleria.entity.BoxType;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.entity.Order;
import com.pasteleriaPri.Pasteleria.entity.OrderProductDetail;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.entity.ProductBox;
import com.pasteleriaPri.Pasteleria.entity.ProductType;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.repository.OrderRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductBoxRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductTypeRepository;
import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;

/** Deleting a resource that still has dependants is a 409 and removes nothing (spec 004, RF-31). */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class ApiDeleteConflictIntTest {

    private static final String BASE = "/api/pasteleria";
    private static final String CONFLICT = "No se puede borrar porque tiene datos asociados.";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private ClientRepository clientRepo;
    @Autowired private OrderRepository orderRepo;
    @Autowired private ProductRepository productRepo;
    @Autowired private ProductBoxRepository boxRepo;
    @Autowired private ProductTypeRepository typeRepo;

    // Only what this test created is removed, children first.
    private final List<Order> orders = new ArrayList<>();
    private final List<ProductBox> boxes = new ArrayList<>();
    private final List<Product> products = new ArrayList<>();
    private final List<ProductType> types = new ArrayList<>();
    private final List<Client> clients = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        orders.forEach(o -> orderRepo.findById(o.getIdOrder()).ifPresent(orderRepo::delete));
        boxes.forEach(b -> boxRepo.findById(b.getIdProductBox()).ifPresent(boxRepo::delete));
        products.forEach(p -> productRepo.findById(p.getIdProduct()).ifPresent(productRepo::delete));
        types.forEach(t -> typeRepo.findById(t.getIdProductType()).ifPresent(typeRepo::delete));
        clients.forEach(c -> clientRepo.findById(c.getIdClient()).ifPresent(clientRepo::delete));
    }

    // ---- data helpers ----

    private Client client() {
        Client c = clientRepo.save(Client.builder().username("c").surname("S").address("A").city("C").phone("1")
                .email("c-" + UUID.randomUUID() + "@test.com").password("x").role(ClientRole.CLIENT).build());
        clients.add(c);
        return c;
    }

    private ProductType type() {
        ProductType t = new ProductType();
        t.setProductTypeName("T-" + UUID.randomUUID());
        t = typeRepo.save(t);
        types.add(t);
        return t;
    }

    private Product product(ProductType type) {
        Product p = productRepo.save(Product.builder().prodName("P-" + UUID.randomUUID()).prodPrice(new BigDecimal("10.00"))
                .prodDescription("d").productType(type).build());
        products.add(p);
        return p;
    }

    private ProductBox box(Product... inside) {
        ProductBox b = new ProductBox();
        b.setTotalPrice(new BigDecimal("10.00"));
        b.setBoxType(BoxType.mixed);
        b.setBoxSize(BoxSize.small);
        b.setProducts(new ArrayList<>(List.of(inside)));
        b = boxRepo.save(b);
        boxes.add(b);
        return b;
    }

    private Order order(Client owner, Product line, ProductBox inBox) {
        Order o = new Order();
        o.setClient(owner);
        o.setDestinationAddress("Calle 1");
        o.setOrderDetails(new ArrayList<>());
        if (line != null) {
            o.getOrderDetails().add(OrderProductDetail.builder().product(line).order(o)
                    .quantity(1).unitPrice(new BigDecimal("10.00")).subtotal(new BigDecimal("10.00")).build());
        }
        o.setProductBoxes(inBox == null ? new ArrayList<>() : new ArrayList<>(List.of(inBox)));
        o = orderRepo.save(o);
        orders.add(o);
        return o;
    }

    private MockHttpServletResponse deleteAsAdmin(String path) throws Exception {
        return mockMvc.perform(delete(BASE + path).with(TestAuth.admin()).with(csrf().asHeader()))
                .andReturn().getResponse();
    }

    private void assertConflict(MockHttpServletResponse r) throws Exception {
        assertThat(r.getStatus()).isEqualTo(409);
        assertThat(objectMapper.readTree(r.getContentAsString(StandardCharsets.UTF_8)).path("message").asString())
                .isEqualTo(CONFLICT);
    }

    // ---- client ----

    @Test
    void clientWithOrdersIs409AndTheOrdersSurvive() throws Exception {
        Client c = client();
        Order o = order(c, null, null);

        assertConflict(deleteAsAdmin("/client/" + c.getIdClient()));

        assertThat(clientRepo.existsById(c.getIdClient())).isTrue();
        assertThat(orderRepo.existsById(o.getIdOrder())).isTrue();
    }

    @Test
    void clientWithoutOrdersIs204() throws Exception {
        Client c = client();

        assertThat(deleteAsAdmin("/client/" + c.getIdClient()).getStatus()).isEqualTo(204);
        assertThat(clientRepo.existsById(c.getIdClient())).isFalse();
    }

    // ---- product ----

    @Test
    void productInAnOrderLineIs409() throws Exception {
        Product p = product(null);
        order(null, p, null);

        assertConflict(deleteAsAdmin("/product/" + p.getIdProduct()));
        assertThat(productRepo.existsById(p.getIdProduct())).isTrue();
    }

    @Test
    void productInsideABoxIs409() throws Exception {
        Product p = product(null);
        box(p);

        assertConflict(deleteAsAdmin("/product/" + p.getIdProduct()));
        assertThat(productRepo.existsById(p.getIdProduct())).isTrue();
    }

    @Test
    void productWithoutDependenciesIs204() throws Exception {
        Product p = product(null);

        assertThat(deleteAsAdmin("/product/" + p.getIdProduct()).getStatus()).isEqualTo(204);
        assertThat(productRepo.existsById(p.getIdProduct())).isFalse();
    }

    @Test
    void adminProductEndpointWithDependenciesIs409() throws Exception {
        Product p = product(null);
        order(null, p, null);

        assertConflict(deleteAsAdmin("/admin/product/" + p.getIdProduct()));
        assertThat(productRepo.existsById(p.getIdProduct())).isTrue();
    }

    // ---- product type ----

    @Test
    void typeWithProductsIs409() throws Exception {
        ProductType t = type();
        Product p = product(t);

        assertConflict(deleteAsAdmin("/productType/" + t.getIdProductType()));

        assertThat(typeRepo.existsById(t.getIdProductType())).isTrue();
        assertThat(productRepo.existsById(p.getIdProduct())).isTrue();
    }

    @Test
    void typeWithoutProductsIs204() throws Exception {
        ProductType t = type();

        assertThat(deleteAsAdmin("/productType/" + t.getIdProductType()).getStatus()).isEqualTo(204);
        assertThat(typeRepo.existsById(t.getIdProductType())).isFalse();
    }

    // ---- product box ----

    @Test
    void boxInAnOrderIs409() throws Exception {
        ProductBox b = box();
        order(null, null, b);

        assertConflict(deleteAsAdmin("/productBox/" + b.getIdProductBox()));
        assertThat(boxRepo.existsById(b.getIdProductBox())).isTrue();
    }

    @Test
    void boxWithoutOrdersIs204() throws Exception {
        ProductBox b = box();

        assertThat(deleteAsAdmin("/productBox/" + b.getIdProductBox()).getStatus()).isEqualTo(204);
        assertThat(boxRepo.existsById(b.getIdProductBox())).isFalse();
    }
}
