package com.pasteleriaPri.Pasteleria.controller.rest;

import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Raw JSON bodies: every amount is a number with exactly 2 decimals (spec 012, RF-7). */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class ApiMoneyJsonIntTest {

    private static final String BASE = "/api/pasteleria";

    @Autowired private MockMvc mockMvc;
    @Autowired private ProductRepository productRepo;
    @Autowired private ClientRepository clientRepo;

    private Product saveProduct(String price) {
        return productRepo.save(Product.builder().prodName("P-" + UUID.randomUUID())
                .prodPrice(new BigDecimal(price)).prodDescription("d").build());
    }

    private String body(RequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn().getResponse().getContentAsString();
    }

    private String increment(MockHttpSession session, Product product) throws Exception {
        return body(post(BASE + "/cart/items/" + product.getIdProduct() + "/increment")
                .with(csrf().asHeader()).session(session));
    }

    @Test
    void productPriceHasTwoDecimals() throws Exception {
        Product product = saveProduct("10.5");

        assertThat(body(get(BASE + "/product/" + product.getIdProduct()))).contains("\"prodPriceDTO\":10.50,");
    }

    @Test
    void emptyCartTotalHasTwoDecimals() throws Exception {
        String json = body(post(BASE + "/cart/items/999999/decrement").with(csrf().asHeader()));

        assertThat(json).contains("\"totalDTO\":0.00}");
    }

    @Test
    void cartOfTenAndTwentyCentsTotalsThirtyCents() throws Exception {
        MockHttpSession session = new MockHttpSession();
        increment(session, saveProduct("0.10"));

        String json = increment(session, saveProduct("0.20"));

        assertThat(json).contains("\"subtotalDTO\":0.10}", "\"subtotalDTO\":0.20}", "\"totalDTO\":0.30}");
    }

    private Client saveAdmin() {
        return clientRepo.save(Client.builder().username("admin").surname("S").address("A").city("C").phone("1")
                .email(UUID.randomUUID() + "@test.com").password("x").role(ClientRole.ADMIN).build());
    }

    @Test
    void createdOrderPaymentHasTwoDecimals() throws Exception {
        String request = """
                {"destinationAddressDTO":"Calle 1","recipientNameDTO":"Ana","recipientEmailDTO":"r@test.com",
                 "recipientPhoneDTO":"1550","productDetailsDTO":[
                 {"productIdDTO":%d,"quantityDTO":1},{"productIdDTO":%d,"quantityDTO":1}]}
                """.formatted(saveProduct("0.10").getIdProduct(), saveProduct("0.20").getIdProduct());

        String json = body(post(BASE + "/order/create").contentType(MediaType.APPLICATION_JSON).content(request)
                .with(csrf().asHeader()).with(TestAuth.asClient(saveAdmin())));

        assertThat(json).containsPattern("\"paymentAmountDTO\":0\\.30[,}]");
    }
}
