package com.pasteleriaPri.Pasteleria.controller.web;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.dto.CartDTO;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.repository.OrderRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import com.pasteleriaPri.Pasteleria.service.IEmailService;
import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.WebAttributes;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;

/** CSRF protection on forms, the admin API and the cart API (RF-6, RF-8, RF-14, RF-17..RF-21, RF-27, RNF-2). */
@ExtendWith(OutputCaptureExtension.class)
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class CsrfIntTest {

    private static final String PAGE = "/pasteleria/error/forbidden";
    private static final String CSRF_MSG = "Tu sesión venció o el formulario ya no es válido. Vuelve a intentarlo.";
    private static final String ROLE_MSG = "No tienes permiso para acceder a esta página.";
    private static final String PASSWORD = "Abcd1234!";
    private static final Pattern FORM_TOKEN = Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"");
    private static final Pattern META_TOKEN = Pattern.compile("<meta name=\"_csrf\" content=\"([^\"]+)\"");
    private static final Pattern META_HEADER = Pattern.compile("<meta name=\"_csrf_header\" content=\"([^\"]+)\"");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ProductRepository productRepo;
    @Autowired
    private ClientRepository clientRepo;
    @Autowired
    private OrderRepository orderRepo;

    @MockitoBean
    private IEmailService emailService;

    // ---- helpers ----

    private MvcResult run(org.springframework.test.web.servlet.RequestBuilder request) throws Exception {
        return mockMvc.perform(request).andReturn();
    }

    private Product saveProduct() {
        return productRepo.save(Product.builder().prodName("P-" + UUID.randomUUID()).prodPrice(new BigDecimal("10.00"))
                .prodDescription("d").build());
    }

    private MockHttpSession cartWithOneProduct(Product p) throws Exception {
        MockHttpSession session = new MockHttpSession();
        run(post("/api/pasteleria/cart/items/" + p.getIdProduct() + "/increment").session(session).with(csrf().asHeader()));
        return session;
    }

    private int cartItems(MockHttpSession session) throws Exception {
        CartDTO cart = (CartDTO) mockMvc.perform(get("/pasteleria/cart").session(session))
                .andExpect(model().attributeExists("cart")).andReturn().getModelAndView().getModel().get("cart");
        return cart.getItemsDTO().size();
    }

    private MockHttpServletRequestBuilder registration(String email) {
        return post("/pasteleria/client")
                .param("usernameDTO", "Ana").param("surnameDTO", "Perez")
                .param("addressDTO", "Calle 123").param("cityDTO", "Cordoba")
                .param("phoneDTO", "15500300").param("emailDTO", email).param("passwordDTO", PASSWORD);
    }

    private MockHttpServletRequestBuilder checkout(MockHttpSession session) {
        return post("/pasteleria/checkout").session(session)
                .param("recipientNameDTO", "Ana Perez").param("recipientEmailDTO", "ana@test.com")
                .param("recipientPhoneDTO", "15500300").param("streetDTO", "Calle 123")
                .param("postalCodeDTO", "5000").param("cityDTO", "Cordoba");
    }

    /** The response of a denied request must be the 403 page; this renders it the way the container would. */
    private String deniedPage(MvcResult denied) throws Exception {
        assertThat(denied.getResponse().getStatus()).isEqualTo(403);
        assertThat(denied.getResponse().getForwardedUrl()).isEqualTo(PAGE);
        Object cause = denied.getRequest().getAttribute(WebAttributes.ACCESS_DENIED_403);
        return mockMvc.perform(get(PAGE).requestAttr(WebAttributes.ACCESS_DENIED_403, cause))
                .andReturn().getResponse().getContentAsString();
    }

    private void assertCsrfDenied(MvcResult denied) throws Exception {
        assertThat(deniedPage(denied)).contains(CSRF_MSG);
        assertThat(denied.getRequest().getAttribute(WebAttributes.ACCESS_DENIED_403)).isInstanceOf(CsrfException.class);
    }

    private static String find(Pattern pattern, String html) {
        Matcher m = pattern.matcher(html);
        assertThat(m.find()).as("pattern %s in page", pattern).isTrue();
        return m.group(1);
    }

    private String html(String path, MockHttpSession session, RequestPostProcessor who) throws Exception {
        var request = get(path);
        if (session != null) {
            request.session(session);
        }
        if (who != null) {
            request.with(who);
        }
        return mockMvc.perform(request).andReturn().getResponse().getContentAsString();
    }

    // ---- RF-18, RF-21: no token or a bad one -> 403 with the CSRF text, nothing changes ----

    @Test
    void registrationWithoutOrWithInvalidTokenIsDeniedAndCreatesNothing() throws Exception {
        String email = UUID.randomUUID() + "@test.com";

        assertCsrfDenied(run(registration(email)));
        assertCsrfDenied(run(registration(email).with(csrf().useInvalidToken())));

        assertThat(clientRepo.findByEmail(email)).isEmpty();
    }

    @Test
    void loginWithoutOrWithInvalidTokenIsDeniedAndDoesNotAuthenticate() throws Exception {
        String email = UUID.randomUUID() + "@test.com";
        run(registration(email).with(csrf()));
        MockHttpSession session = new MockHttpSession();

        assertCsrfDenied(run(post("/pasteleria/login").session(session).param("emailDTO", email).param("passwordDTO", PASSWORD)));
        assertCsrfDenied(run(post("/pasteleria/login").session(session).with(csrf().useInvalidToken())
                .param("emailDTO", email).param("passwordDTO", PASSWORD)));

        assertThat(html("/pasteleria", session, null)).doesNotContain("Hola, Ana");
    }

    @Test
    void contactWithoutOrWithInvalidTokenIsDeniedAndSendsNothing() throws Exception {
        assertCsrfDenied(run(post("/pasteleria/contact").param("nameDTO", "Ana")));
        assertCsrfDenied(run(post("/pasteleria/contact").with(csrf().useInvalidToken()).param("nameDTO", "Ana")));

        verify(emailService, never()).sendContactMessage(any());
    }

    @Test
    void cartAddRemoveAndClearAreDeniedWithoutTokenAndKeepTheCart() throws Exception {
        Product p = saveProduct();
        MockHttpSession session = cartWithOneProduct(p);

        assertCsrfDenied(run(post("/pasteleria/cart/clear").session(session)));
        assertCsrfDenied(run(post("/pasteleria/cart/" + p.getIdProduct() + "/remove").session(session)
                .with(csrf().useInvalidToken())));
        assertCsrfDenied(run(post("/pasteleria/cart/add").session(session).param("productId", "" + saveProduct().getIdProduct())));

        assertThat(cartItems(session)).isEqualTo(1);
    }

    @Test
    void checkoutWithoutTokenIsDeniedAndCreatesNoOrder() throws Exception {
        MockHttpSession session = cartWithOneProduct(saveProduct());
        long before = orderRepo.count();

        assertCsrfDenied(run(checkout(session)));
        assertCsrfDenied(run(checkout(session).with(csrf().useInvalidToken())));

        assertThat(orderRepo.count()).isEqualTo(before);
        assertThat(cartItems(session)).isEqualTo(1);
    }

    @Test
    void panelActionsAsAdminWithoutOrWithInvalidTokenAreDeniedAndKeepTheData() throws Exception {
        Product p = saveProduct();
        String delete = "/pasteleria/admin/product/" + p.getIdProduct() + "/delete";

        assertCsrfDenied(run(post(delete).with(TestAuth.admin())));
        assertCsrfDenied(run(post(delete).with(TestAuth.admin()).with(csrf().useInvalidToken())));

        assertThat(productRepo.existsById(p.getIdProduct())).isTrue();
    }

    @Test
    void adminAndCartApiWithoutTokenAreDeniedWithoutAPage() throws Exception {
        Product p = saveProduct();
        long before = productRepo.count();

        MockHttpServletResponse create = run(post("/api/pasteleria/admin/product").with(TestAuth.admin())
                .param("prodNameDTO", "api-" + UUID.randomUUID()).param("prodPriceDTO", "5")
                .param("prodDescriptionDTO", "d")).getResponse();
        MockHttpServletResponse inc = run(post("/api/pasteleria/cart/items/" + p.getIdProduct() + "/increment")
                .session(new MockHttpSession())).getResponse();

        for (MockHttpServletResponse r : new MockHttpServletResponse[]{create, inc}) {
            assertThat(r.getStatus()).isEqualTo(403);
            assertThat(r.getForwardedUrl()).isNull();
            assertThat(r.getContentAsString()).doesNotContain("<html");
        }
        assertThat(productRepo.count()).isEqualTo(before);
    }

    // ---- valid token: everything works ----

    @Test
    void validTokenLetsFormsAndApisWork() throws Exception {
        String email = UUID.randomUUID() + "@test.com";
        Product p = saveProduct();
        MockHttpSession session = new MockHttpSession();

        assertThat(run(registration(email).with(csrf())).getResponse().getStatus()).isEqualTo(302);
        assertThat(clientRepo.findByEmail(email)).isPresent();
        assertThat(run(post("/pasteleria/login").session(session).with(csrf())
                .param("emailDTO", email).param("passwordDTO", PASSWORD)).getResponse().getRedirectedUrl())
                .isEqualTo("/pasteleria");
        assertThat(run(post("/pasteleria/contact").with(csrf()).param("nameDTO", "Ana")).getResponse().getStatus())
                .isEqualTo(302);
        assertThat(run(post("/api/pasteleria/cart/items/" + p.getIdProduct() + "/increment").session(session)
                .with(csrf().asHeader())).getResponse().getStatus()).isEqualTo(200);
        assertThat(run(post("/pasteleria/cart/clear").session(session).with(csrf())).getResponse().getStatus())
                .isEqualTo(302);
        assertThat(run(post("/pasteleria/admin/product/" + p.getIdProduct() + "/delete").with(TestAuth.admin())
                .with(csrf())).getResponse().getStatus()).isEqualTo(302);
        assertThat(productRepo.existsById(p.getIdProduct())).isFalse();
    }

    @Test
    void checkoutWithValidTokenPlacesTheOrder() throws Exception {
        MockHttpSession session = cartWithOneProduct(saveProduct());
        long before = orderRepo.count();

        MockHttpServletResponse r = run(checkout(session).with(csrf())).getResponse();

        assertThat(r.getRedirectedUrl()).isEqualTo("/pasteleria/checkout/confirmation");
        assertThat(orderRepo.count()).isEqualTo(before + 1);
    }

    @Test
    void adminApiWithHeaderTokenWorks() throws Exception {
        MockHttpServletResponse r = run(post("/api/pasteleria/admin/product").with(TestAuth.admin()).with(csrf().asHeader())
                .param("prodNameDTO", "api-" + UUID.randomUUID()).param("prodPriceDTO", "5")
                .param("prodDescriptionDTO", "d")).getResponse();

        assertThat(r.getStatus()).isEqualTo(201);
    }

    // ---- RF-19: the token reaches the page, and the page's own token is accepted ----

    @Test
    void everyPostFormCarriesTheTokenAndEveryPageHasTheMetaTags() throws Exception {
        Product p = saveProduct();
        MockHttpSession cart = cartWithOneProduct(p);
        String[][] pages = {
                {"/pasteleria", null}, {"/pasteleria/login", null}, {"/pasteleria/client/new", null},
                {"/pasteleria/product/" + p.getIdProduct(), null}, {"/pasteleria/cart", "cart"},
                {"/pasteleria/checkout", "cart"}, {"/pasteleria/admin/product", "admin"},
                {"/pasteleria/admin/product/new", "admin"},
                {"/pasteleria/admin/product/" + p.getIdProduct() + "/edit", "admin"},
                {"/pasteleria/admin/order", "admin"}};
        int postForms = 0;
        for (String[] page : pages) {
            RequestPostProcessor who = "admin".equals(page[1]) ? TestAuth.admin() : null;
            String html = html(page[0], "cart".equals(page[1]) ? cart : null, who);
            assertThat(html).as(page[0]).contains("<meta name=\"_csrf\" content=\"")
                    .contains("<meta name=\"_csrf_header\" content=\"");
            for (String form : html.split("(?i)<form")) {
                String tag = form.substring(0, Math.max(0, form.indexOf('>') + 1));
                if (tag.contains("method=\"post\"")) {
                    postForms++;
                    assertThat(form.substring(0, form.indexOf("</form>"))).as(page[0]).contains("name=\"_csrf\"");
                }
            }
        }
        assertThat(postForms).isGreaterThan(6);
        // The logout form of the header, for a signed-in CLIENT.
        assertThat(html("/pasteleria", null, TestAuth.client())).contains("/pasteleria/logout").contains("name=\"_csrf\"");
    }

    @Test
    void theTokenOfTheFormIsAcceptedAsFormFieldAndTheMetaOneAsHeader() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String page = html("/pasteleria/client/new", session, null);
        String email = UUID.randomUUID() + "@test.com";

        MockHttpServletResponse r = run(registration(email).session(session).param("_csrf", find(FORM_TOKEN, page))).getResponse();

        assertThat(r.getStatus()).isEqualTo(302);
        assertThat(clientRepo.findByEmail(email)).isPresent();

        String meta = html("/pasteleria", session, null);
        Product p = saveProduct();
        MockHttpServletResponse api = run(post("/api/pasteleria/cart/items/" + p.getIdProduct() + "/increment").session(session)
                .header(find(META_HEADER, meta), find(META_TOKEN, meta))).getResponse();
        assertThat(api.getStatus()).isEqualTo(200);
    }

    // ---- RF-20: the token is renewed on login and discarded on logout ----

    @Test
    void tokenIssuedBeforeLoginNoLongerWorksAfterIt() throws Exception {
        String email = UUID.randomUUID() + "@test.com";
        run(registration(email).with(csrf()));
        MockHttpSession session = new MockHttpSession();
        String oldToken = find(FORM_TOKEN, html("/pasteleria/login", session, null));

        run(post("/pasteleria/login").session(session).param("_csrf", oldToken)
                .param("emailDTO", email).param("passwordDTO", PASSWORD));

        assertCsrfDenied(run(registration(UUID.randomUUID() + "@test.com").session(session).param("_csrf", oldToken)));
    }

    @Test
    void tokenOfALoggedOutSessionNoLongerWorks() throws Exception {
        MockHttpSession session = new MockHttpSession();
        String token = find(FORM_TOKEN, html("/pasteleria/client/new", session, null));

        run(post("/pasteleria/logout").session(session));

        assertCsrfDenied(run(registration(UUID.randomUUID() + "@test.com").session(session).param("_csrf", token)));
    }

    // ---- RF-6, RF-8: permissions beat CSRF ----

    @Test
    void guestWritingToAProtectedRouteWithoutTokenGoesToLoginNotToCsrf() throws Exception {
        for (String path : new String[]{"/pasteleria/admin/product/1/delete", "/pasteleria/inexistente"}) {
            MockHttpServletResponse r = run(post(path)).getResponse();

            assertThat(r.getStatus()).as(path).isEqualTo(302);
            assertThat(r.getRedirectedUrl()).as(path).isEqualTo("/pasteleria/login");
        }
    }

    @Test
    void clientWritingToThePanelGetsTheRoleDenialWithAndWithoutToken() throws Exception {
        for (RequestPostProcessor token : new RequestPostProcessor[]{csrf(), csrf().useInvalidToken(), null}) {
            var request = post("/pasteleria/admin/product/1/delete").with(TestAuth.client());
            MvcResult r = run(token == null ? request : request.with(token));

            assertThat(deniedPage(r)).contains(ROLE_MSG).doesNotContain(CSRF_MSG);
            assertThat(r.getRequest().getAttribute(WebAttributes.ACCESS_DENIED_403)).isNotInstanceOf(CsrfException.class);
        }
    }

    @Test
    void guestAndClientOnTheAdminApiGetAJsonErrorWithoutToken() throws Exception {
        MockHttpServletResponse guest = run(post("/api/pasteleria/admin/product")).getResponse();
        MockHttpServletResponse client = run(post("/api/pasteleria/admin/product").with(TestAuth.client())).getResponse();

        assertThat(guest.getStatus()).isEqualTo(401);
        assertThat(guest.getContentAsString()).contains("Inicia sesión para continuar.");
        assertThat(client.getStatus()).isEqualTo(403);
        assertThat(client.getContentAsString()).contains("No tienes permiso para realizar esta acción.");
        for (MockHttpServletResponse r : new MockHttpServletResponse[]{guest, client}) {
            assertThat(r.getForwardedUrl()).isNull();
            assertThat(r.getRedirectedUrl()).isNull();
        }
    }

    // ---- RF-14, RF-17, RF-27 ----

    @Test
    void logoutWorksWithoutToken() throws Exception {
        MockHttpServletResponse r = run(post("/pasteleria/logout").with(TestAuth.client())).getResponse();

        assertThat(r.getStatus()).isEqualTo(302);
        assertThat(r.getRedirectedUrl()).isEqualTo("/pasteleria");
    }

    @Test
    void loginByAnAlreadyAuthenticatedPersonIsIgnoredWithoutEvaluatingTheToken() throws Exception {
        for (RequestPostProcessor token : new RequestPostProcessor[]{csrf().useInvalidToken(), null}) {
            var request = post("/pasteleria/login").with(TestAuth.client()).param("emailDTO", "x@test.com");
            MockHttpServletResponse r = run(token == null ? request : request.with(token)).getResponse();

            assertThat(r.getStatus()).isEqualTo(302);
            assertThat(r.getRedirectedUrl()).isEqualTo("/pasteleria");
        }
    }

    @Test
    void restApiWritesOutsideAdminAndCartNeedAToken() throws Exception {
        String body = "{\"usernameDTO\":\"Ana\",\"surnameDTO\":\"Perez\",\"addressDTO\":\"Calle 123\",\"cityDTO\":\"Cordoba\","
                + "\"phoneDTO\":\"15500300\",\"emailDTO\":\"" + UUID.randomUUID() + "@test.com\",\"passwordDTO\":\"" + PASSWORD + "\"}";
        var create = post("/api/pasteleria/client/create").contentType("application/json").content(body);

        MockHttpServletResponse without = run(create).getResponse();
        MockHttpServletResponse with = run(post("/api/pasteleria/client/create").contentType("application/json")
                .content(body).with(csrf().asHeader())).getResponse();

        assertThat(without.getStatus()).isEqualTo(403);
        assertThat(without.getContentAsString()).contains("Tu sesión venció o la petición ya no es válida.");
        assertThat(with.getStatus()).isEqualTo(201);
    }

    // ---- RNF-2: the token never travels in a URL nor reaches the log ----

    @Test
    void tokenNeverShowsUpInRedirectsNorInTheLog(CapturedOutput output) throws Exception {
        MockHttpSession session = new MockHttpSession();
        String token = find(FORM_TOKEN, html("/pasteleria/client/new", session, null));

        MockHttpServletResponse ok = run(registration(UUID.randomUUID() + "@test.com").session(session).param("_csrf", token)).getResponse();
        MockHttpServletResponse denied = run(registration(UUID.randomUUID() + "@test.com").param("_csrf", token)).getResponse();

        assertThat(ok.getRedirectedUrl()).doesNotContain(token);
        assertThat(denied.getRedirectedUrl()).isNull();
        assertThat(denied.getForwardedUrl()).doesNotContain(token);
        assertThat(output.getAll()).doesNotContain(token);
    }
}
