package com.pasteleriaPri.Pasteleria.controller.web;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.dto.CartDTO;
import com.pasteleriaPri.Pasteleria.dto.CheckoutFormDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import com.pasteleriaPri.Pasteleria.service.IEmailService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.UUID;

import static com.pasteleriaPri.Pasteleria.support.TestAuth.asClient;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** End to end purchase paths with CSRF on: guest, account without login, signed-in buyers, login from checkout. */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class CheckoutFlowIntTest {

    private static final String PASSWORD = "Abcd1234!";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ProductRepository productRepo;
    @Autowired
    private ClientRepository clientRepo;
    @Autowired
    private PasswordEncoder encoder;
    @MockitoBean
    private IEmailService emailService;

    private Product saveProduct() {
        return productRepo.save(Product.builder().prodName("P-" + UUID.randomUUID()).prodPrice(new BigDecimal("10.00"))
                .prodDescription("d").build());
    }

    private Client saveAccount(ClientRole role) {
        return clientRepo.save(Client.builder().username("Cuenta").surname("Test").address("Calle 1")
                .city("Cordoba").phone("15500300").email(UUID.randomUUID() + "@test.com")
                .password(encoder.encode(PASSWORD)).role(role).build());
    }

    private void addToCart(MockHttpSession session, Product p) throws Exception {
        mockMvc.perform(post("/api/pasteleria/cart/items/" + p.getIdProduct() + "/increment")
                .with(csrf().asHeader()).session(session)).andExpect(status().isOk());
    }

    private CartDTO checkoutCart(MockHttpSession session, RequestPostProcessor auth) throws Exception {
        MvcResult page = mockMvc.perform(get("/pasteleria/checkout").session(session).with(auth))
                .andExpect(status().isOk()).andReturn();
        return (CartDTO) page.getModelAndView().getModel().get("cart");
    }

    private OrderDTO confirm(MockHttpSession session, RequestPostProcessor auth, String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/pasteleria/checkout").with(csrf()).with(auth).session(session)
                        .param("recipientNameDTO", "Marta Gómez").param("recipientEmailDTO", email)
                        .param("recipientPhoneDTO", "1155").param("streetDTO", "Calle Falsa 123")
                        .param("cityDTO", "Rosario"))
                .andExpect(status().isFound()).andReturn();
        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/pasteleria/checkout/confirmation");
        return (OrderDTO) result.getFlashMap().get("order");
    }

    private static final RequestPostProcessor GUEST = request -> request;

    @Test
    void guestBuysWithoutLoggingInAndOrderHasNoClient() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(get("/pasteleria/product").session(session)).andExpect(status().isOk());
        addToCart(session, saveProduct());
        assertThat(checkoutCart(session, GUEST).getItemsDTO()).hasSize(1);

        OrderDTO order = confirm(session, GUEST, "marta@test.com");

        assertThat(order.getClientDTO()).isNull();
        assertThat(order.getRecipientNameDTO()).isEqualTo("Marta Gómez");
        assertThat(order.getRecipientEmailDTO()).isEqualTo("marta@test.com");
        assertThat(order.getDestinationAddressDTO()).contains("Calle Falsa 123").contains("Rosario");
        verify(emailService).sendOrderConfirmationToClient(any());
        verify(emailService).sendOrderConfirmationToShop(any());
    }

    @Test
    void existingAccountBuyingWithoutLoginStillPlacesAGuestOrder() throws Exception {
        Client account = saveAccount(ClientRole.CLIENT);
        MockHttpSession session = new MockHttpSession();
        addToCart(session, saveProduct());

        OrderDTO order = confirm(session, GUEST, account.getEmail());

        assertThat(order.getClientDTO()).isNull();
        assertThat(order.getRecipientEmailDTO()).isEqualTo(account.getEmail());
    }

    @Test
    void signedInClientAndAdminSeeThePrefilledFormAndOrdersLinkToTheirAccount() throws Exception {
        for (ClientRole role : new ClientRole[]{ClientRole.CLIENT, ClientRole.ADMIN}) {
            Client account = saveAccount(role);
            RequestPostProcessor auth = asClient(account);
            MockHttpSession session = new MockHttpSession();
            addToCart(session, saveProduct());

            MvcResult page = mockMvc.perform(get("/pasteleria/checkout").session(session).with(auth))
                    .andExpect(status().isOk()).andReturn();
            CheckoutFormDTO form = (CheckoutFormDTO) page.getModelAndView().getModel().get("checkoutForm");
            assertThat(form.getRecipientEmailDTO()).isEqualTo(account.getEmail());
            assertThat(form.getStreetDTO()).isEqualTo("Calle 1");

            OrderDTO order = confirm(session, auth, account.getEmail());

            assertThat(order.getClientDTO()).isNotNull();
            assertThat(order.getClientDTO().getIdClientDTO()).isEqualTo(account.getIdClient());
        }
    }

    @Test
    void guestLogsInFromCheckoutLinkAndComesBackWithTheSameThreeProducts() throws Exception {
        Client account = saveAccount(ClientRole.CLIENT);
        MockHttpSession session = new MockHttpSession();
        for (int i = 0; i < 3; i++) {
            addToCart(session, saveProduct());
        }
        assertThat(checkoutCart(session, GUEST).getItemsDTO()).hasSize(3);

        MvcResult login = mockMvc.perform(post("/pasteleria/login").with(csrf()).session(session)
                        .param("emailDTO", account.getEmail()).param("passwordDTO", PASSWORD)
                        .param("origin", "/pasteleria/checkout"))
                .andExpect(status().isFound()).andReturn();
        assertThat(login.getResponse().getRedirectedUrl()).isEqualTo("/pasteleria/checkout");

        assertThat(checkoutCart(session, GUEST).getItemsDTO()).hasSize(3);
    }
}
