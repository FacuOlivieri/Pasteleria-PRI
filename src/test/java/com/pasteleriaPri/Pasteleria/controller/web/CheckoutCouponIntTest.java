package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.ClientRole;
import com.pasteleriaPri.Pasteleria.entity.Coupon;
import com.pasteleriaPri.Pasteleria.entity.CouponClientUsage;
import com.pasteleriaPri.Pasteleria.entity.DiscountType;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.helpers.CouponRules;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.repository.CouponClientUsageRepository;
import com.pasteleriaPri.Pasteleria.repository.CouponRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import com.pasteleriaPri.Pasteleria.service.IEmailService;
import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Coupons in the web checkout. The cart holds one product of $ 20.000,00. */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class CheckoutCouponIntTest {

    private static final String CHECKOUT = "/pasteleria/checkout";
    private static final String APPLY = CHECKOUT + "/coupon";
    private static final String REMOVE = CHECKOUT + "/coupon/remove";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ProductRepository products;
    @Autowired
    private ClientRepository clients;
    @Autowired
    private CouponRepository coupons;
    @Autowired
    private CouponClientUsageRepository usages;
    @MockitoBean
    private IEmailService emailService;

    private final MockHttpSession session = new MockHttpSession();
    private Product product;
    private Client buyer;
    private RequestPostProcessor auth;

    @BeforeEach
    void fillTheCart() throws Exception {
        product = products.save(Product.builder().prodName("P-" + UUID.randomUUID())
                .prodPrice(new BigDecimal("20000.00")).prodDescription("d").build());
        buyer = clients.save(Client.builder().username("Ana").surname("Test").address("Calle 1").city("Cordoba")
                .phone("155").email(UUID.randomUUID() + "@test.com").role(ClientRole.CLIENT).build());
        auth = TestAuth.asClient(buyer);
        mockMvc.perform(post("/api/pasteleria/cart/items/" + product.getIdProduct() + "/increment")
                .with(csrf().asHeader()).session(session)).andExpect(status().isOk());
    }

    @AfterEach
    void deleteCoupons() {
        usages.deleteAll();
        coupons.deleteAll();
    }

    private Coupon coupon(String code, String amount) {
        return coupons.save(new Coupon(null, code, DiscountType.FIXED_AMOUNT, new BigDecimal(amount), null,
                5, null, 0, null, true));
    }

    private MockHttpServletRequestBuilder send(String path, String typed, String applied) {
        return post(path).with(csrf()).session(session)
                .param("recipientNameDTO", "Marta Gomez").param("recipientEmailDTO", "marta@test.com")
                .param("recipientPhoneDTO", "1155").param("streetDTO", "Calle Falsa 123")
                .param("postalCodeDTO", "2000").param("cityDTO", "Rosario")
                .param("couponDTO", typed).param("appliedCouponDTO", applied);
    }

    private String html(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String apply(String typed) throws Exception {
        return html(send(APPLY, typed, "").with(auth));
    }

    @Test
    void aGuestSeesTheNoticeInsteadOfTheField() throws Exception {
        assertThat(html(get(CHECKOUT).session(session)))
                .contains(CouponRules.GUEST).doesNotContain("name=\"couponDTO\"");
        assertThat(html(send(APPLY, "VERANO20", ""))).contains(CouponRules.GUEST);
    }

    @Test
    void applyingShowsSubtotalDiscountAndTotalAndKeepsTheData() throws Exception {
        coupon("VERANO20", "5000.00");

        assertThat(apply(" verano20 "))
                .contains("Subtotal", "$ 20000,00".replace("20000", "20.000"), "Descuento (VERANO20)",
                        "$ 5.000,00", "$ 15.000,00", "value=\"Marta Gomez\"", "value=\"Calle Falsa 123\"")
                .containsPattern("name=\"appliedCouponDTO\"[^>]*value=\"VERANO20\"")
                .contains("Quitar cupón");
    }

    @Test
    void eachRejectionShowsItsMessageAccessibly() throws Exception {
        coupon("APAGADO", "10.00").setActive(false);
        Coupon off = coupon("OFF12", "10.00");
        off.setActive(false);
        off.setExpiresOn(LocalDate.now().minusDays(1));
        coupons.save(off);
        Coupon old = coupon("VIEJO", "10.00");
        old.setExpiresOn(LocalDate.now().minusDays(1));
        coupons.save(old);
        Coupon full = coupon("LLENO", "10.00");
        full.setUsedCount(5);
        coupons.save(full);
        Coupon mine = coupon("MIO12", "10.00");
        mine.setPerClientLimit(1);
        coupons.save(mine);
        usages.save(new CouponClientUsage(null, mine, buyer.getIdClient(), 1));
        coupon("ENORME", "20000.00");

        assertThat(apply("NOEXISTE"))
                .contains(CouponRules.INVALID, "role=\"alert\"", "aria-invalid=\"true\"",
                        "aria-describedby=\"coupon-error\"", "id=\"coupon-error\"", "for=\"coupon\"")
                .doesNotContain("Descuento (");
        assertThat(apply("OFF12")).contains(CouponRules.INVALID);
        assertThat(apply("VIEJO")).contains(CouponRules.EXPIRED);
        assertThat(apply("LLENO")).contains(CouponRules.EXHAUSTED);
        assertThat(apply("MIO12")).contains(CouponRules.CLIENT_EXHAUSTED);
        assertThat(apply("ENORME")).contains(CouponRules.COVERS_TOTAL);
    }

    @Test
    void anotherCodeReplacesTheAppliedOneAndItCanBeRemoved() throws Exception {
        coupon("UNO11", "1000.00");
        coupon("DOS22", "2000.00");

        assertThat(html(send(APPLY, "DOS22", "UNO11").with(auth)))
                .contains("Descuento (DOS22)", "$ 18.000,00").doesNotContain("UNO11");
        assertThat(html(send(REMOVE, "DOS22", "DOS22").with(auth)))
                .contains("$ 20.000,00").doesNotContain("Descuento (", "DOS22");
        assertThat(apply("   ")).doesNotContain("role=\"alert\"", "Descuento (");
    }

    @Test
    void applyingNeedsACsrfToken() throws Exception {
        mockMvc.perform(post(APPLY).with(auth).session(session)).andExpect(status().isForbidden());
    }
}
