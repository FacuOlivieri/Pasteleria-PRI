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
import com.pasteleriaPri.Pasteleria.service.IOrderService;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static com.pasteleriaPri.Pasteleria.support.TestAuth.admin;
import static com.pasteleriaPri.Pasteleria.support.TestAuth.asClient;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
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
    @MockitoSpyBean
    private IEmailService emailService;
    @MockitoSpyBean
    private IOrderService orderService;
    @MockitoBean
    private JavaMailSender mailSender;

    @BeforeEach
    void stubMailSender() {
        when(mailSender.createMimeMessage()).thenAnswer(invocation -> new MimeMessage((Session) null));
    }

    private Product saveProduct() {
        return saveProduct("10.00");
    }

    private Product saveProduct(String price) {
        return productRepo.save(Product.builder().prodName("P-" + UUID.randomUUID()).prodPrice(new BigDecimal(price))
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
                        .param("postalCodeDTO", "2000").param("cityDTO", "Rosario"))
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

    @Test
    void twoSimultaneousConfirmationsCreateOneOrderAndBothShowIt() throws Exception {
        MockHttpSession session = new MockHttpSession();
        addToCart(session, saveProduct());
        // Keeps the first order open long enough for the second click to arrive before the cart is emptied.
        doAnswer(invocation -> {
            Thread.sleep(500);
            return invocation.callRealMethod();
        }).when(orderService).createOrder(any());
        CyclicBarrier bothReady = new CyclicBarrier(2);
        Callable<OrderDTO> click = () -> {
            bothReady.await(10, TimeUnit.SECONDS);
            return confirm(session, GUEST, "marta@test.com");
        };

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<OrderDTO> first = pool.submit(click);
            Future<OrderDTO> second = pool.submit(click);

            assertThat(first.get(30, TimeUnit.SECONDS).getIdOrderDTO())
                    .isEqualTo(second.get(30, TimeUnit.SECONDS).getIdOrderDTO());
        } finally {
            pool.shutdownNow();
        }
        verify(orderService, times(1)).createOrder(any());
    }

    @Test
    void aLateSecondConfirmationShowsTheSameOrderAndANewCartCreatesAnother() throws Exception {
        MockHttpSession session = new MockHttpSession();
        addToCart(session, saveProduct());

        OrderDTO order = confirm(session, GUEST, "marta@test.com");
        OrderDTO repeated = confirm(session, GUEST, "marta@test.com");
        addToCart(session, saveProduct());
        OrderDTO next = confirm(session, GUEST, "marta@test.com");

        assertThat(repeated.getIdOrderDTO()).isEqualTo(order.getIdOrderDTO());
        assertThat(next.getIdOrderDTO()).isNotEqualTo(order.getIdOrderDTO());
        verify(orderService, times(2)).createOrder(any());
    }

    @Test
    void afterADoubleClickTheNextPurchaseShowsItsOwnConfirmation() throws Exception {
        MockHttpSession session = new MockHttpSession();
        addToCart(session, saveProduct());
        confirm(session, GUEST, "marta@test.com");
        confirm(session, GUEST, "marta@test.com");
        mockMvc.perform(get("/pasteleria/checkout/confirmation").session(session)).andExpect(status().isOk());
        addToCart(session, saveProduct());

        OrderDTO next = confirm(session, GUEST, "marta@test.com");

        MvcResult page = mockMvc.perform(get("/pasteleria/checkout/confirmation").session(session))
                .andExpect(status().isOk()).andReturn();
        OrderDTO shown = (OrderDTO) page.getModelAndView().getModel().get("order");
        assertThat(shown.getIdOrderDTO()).isEqualTo(next.getIdOrderDTO());
    }

    @Test
    void confirmingAnEmptyCartWithoutAPreviousOrderGoesBackToTheCart() throws Exception {
        MvcResult result = mockMvc.perform(post("/pasteleria/checkout").with(csrf()))
                .andExpect(status().isFound()).andReturn();

        assertThat(result.getResponse().getRedirectedUrl()).isEqualTo("/pasteleria/cart");
        assertThat(result.getFlashMap().get("cartMessage"))
                .isEqualTo("Tu carrito está vacío, no hay nada que confirmar.");
    }

    @Test
    void amountsAreShownExactlyInCartCheckoutConfirmationPanelAndEmails() throws Exception {
        assertAmountsShown("$ 1.234,50", saveProduct("1234.50"));
        assertAmountsShown("$ 0,30", saveProduct("0.10"), saveProduct("0.20"));
    }

    /** Buys one of each product and looks for the exact total in every page and email that prints it. */
    private void assertAmountsShown(String total, Product... products) throws Exception {
        org.mockito.Mockito.clearInvocations(mailSender);
        MockHttpSession session = new MockHttpSession();
        for (Product product : products) {
            addToCart(session, product);
        }
        String cell = ">" + total + "<";
        assertThat(html(get("/pasteleria/cart").session(session))).contains(cell);
        assertThat(html(get("/pasteleria/checkout").session(session))).contains(cell);

        OrderDTO order = confirm(session, GUEST, "marta@test.com");

        assertThat(html(get("/pasteleria/checkout/confirmation").flashAttr("order", order))).contains(cell);
        assertThat(html(get("/pasteleria/admin/order/" + order.getIdOrderDTO()).with(admin()))).contains(cell);
        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, times(2)).send(sent.capture());
        for (MimeMessage message : sent.getAllValues()) {
            assertThat(body(message)).contains(cell);
        }
    }

    private String html(RequestBuilder request) throws Exception {
        return mockMvc.perform(request).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static String body(Part part) throws Exception {
        if (!(part.getContent() instanceof Multipart multipart)) {
            return String.valueOf(part.getContent());
        }
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < multipart.getCount(); i++) {
            text.append(body(multipart.getBodyPart(i)));
        }
        return text.toString();
    }
}
