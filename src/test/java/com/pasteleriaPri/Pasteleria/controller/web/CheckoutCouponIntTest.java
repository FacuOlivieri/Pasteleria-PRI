package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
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
import com.pasteleriaPri.Pasteleria.service.IOrderService;
import jakarta.mail.MessagingException;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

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
    @Autowired
    private IOrderService orderService;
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
    void anInvalidEmailShowsTheReasonAndKeepsTheCouponAndTheCart() throws Exception {
        coupon("VERANO20", "5000.00");
        MockHttpServletRequestBuilder request = send(CHECKOUT, "VERANO20", "VERANO20").with(auth);
        request.with(r -> { r.setParameter("recipientEmailDTO", "marta"); return r; });

        assertThat(html(request))
                .contains("El email no es válido.", "value=\"Calle Falsa 123\"", "$ 15.000,00")
                .containsPattern("name=\"appliedCouponDTO\"[^>]*value=\"VERANO20\"");
        assertThat(html(get(CHECKOUT).session(session))).contains(product.getProdName());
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

    private Coupon reload(Coupon coupon) {
        return coupons.findById(coupon.getIdCoupon()).orElseThrow();
    }

    private OrderDTO confirmed(String code) throws Exception {
        MvcResult result = mockMvc.perform(send(CHECKOUT, code, code).with(auth))
                .andExpect(redirectedUrl(CHECKOUT + "/confirmation")).andReturn();
        return (OrderDTO) result.getFlashMap().get("order");
    }

    @Test
    void confirmingSavesTheDiscountedOrderAndCountsTheUse() throws Exception {
        Coupon coupon = coupon("VERANO20", "5000.00");
        coupon.setPerClientLimit(2);
        coupons.save(coupon);
        doThrow(new MessagingException("SMTP is down")).when(emailService).sendOrderConfirmationToShop(any());

        OrderDTO order = confirmed("VERANO20");

        OrderDTO saved = orderService.findById(order.getIdOrderDTO()).orElseThrow();
        assertThat(saved.getCouponCodeDTO()).isEqualTo("VERANO20");
        assertThat(saved.getSubtotalDTO()).isEqualByComparingTo("20000.00");
        assertThat(saved.getDiscountDTO()).isEqualByComparingTo("5000.00");
        assertThat(saved.getPaymentDTO().getPaymentAmountDTO()).isEqualByComparingTo("15000.00");
        assertThat(reload(coupon).getUsedCount()).isEqualTo(1);
        assertThat(usages.findByCouponIdCouponAndClientId(coupon.getIdCoupon(), buyer.getIdClient()))
                .get().extracting(CouponClientUsage::getUses).isEqualTo(1);
    }

    /** Applies, changes something behind the buyer's back and confirms. */
    private void assertRejectedOnConfirm(Consumer<Coupon> change, String message) throws Exception {
        Coupon coupon = coupon("CAMBIA", "5000.00");
        assertThat(apply("CAMBIA")).contains("Descuento (CAMBIA)");
        change.accept(coupon);
        coupons.save(coupon);
        int used = coupon.getUsedCount();
        long orders = orderService.count();

        assertThat(html(send(CHECKOUT, "CAMBIA", "CAMBIA").with(auth)))
                .contains(message, "value=\"Marta Gomez\"", "value=\"Calle Falsa 123\"", product.getProdName())
                .doesNotContain("appliedCouponDTO", "Descuento (");
        assertThat(orderService.count()).isEqualTo(orders);
        assertThat(reload(coupon).getUsedCount()).isEqualTo(used);
    }

    @Test
    void exhaustedBeforeConfirming() throws Exception {
        assertRejectedOnConfirm(coupon -> coupon.setUsedCount(5), CouponRules.EXHAUSTED);
    }

    @Test
    void deactivatedBeforeConfirming() throws Exception {
        assertRejectedOnConfirm(coupon -> coupon.setActive(false), CouponRules.INVALID);
    }

    @Test
    void expiredBeforeConfirming() throws Exception {
        assertRejectedOnConfirm(coupon -> coupon.setExpiresOn(LocalDate.now().minusDays(1)), CouponRules.EXPIRED);
    }

    @Test
    void theDiscountIsRecalculatedWithTheCurrentPrice() throws Exception {
        coupons.save(new Coupon(null, "DIEZ10", DiscountType.PERCENTAGE, new BigDecimal("10.00"), null,
                5, null, 0, null, true));
        assertThat(apply("DIEZ10")).contains("$ 18.000,00");
        product.setProdPrice(new BigDecimal("30000.00"));
        products.save(product);

        assertThat(confirmed("DIEZ10").getPaymentDTO().getPaymentAmountDTO()).isEqualByComparingTo("27000.00");
    }

    @Test
    void aGuestForcingACodeGetsNoOrder() throws Exception {
        coupon("VERANO20", "5000.00");
        long orders = orderService.count();

        assertThat(html(send(CHECKOUT, "VERANO20", ""))).contains(CouponRules.GUEST);
        assertThat(orderService.count()).isEqualTo(orders);
    }

    @Test
    void ordersWithoutACouponStayAsBefore() throws Exception {
        OrderDTO order = confirmed("");

        assertThat(order.getCouponCodeDTO()).isNull();
        assertThat(order.getSubtotalDTO()).isNull();
        assertThat(order.getDiscountDTO()).isNull();
        assertThat(order.getPaymentDTO().getPaymentAmountDTO()).isEqualByComparingTo("20000.00");
        verify(emailService).sendOrderConfirmationToClient(any());
        verify(emailService).sendOrderConfirmationToShop(any());
    }

    @Test
    void whatWasTypedMustMatchTheAppliedCouponToConfirm() throws Exception {
        coupon("UNO11", "1000.00");
        coupon("DOS22", "2000.00");
        long orders = orderService.count();

        assertThat(html(send(CHECKOUT, "UNO11", "").with(auth))).contains("Descuento (UNO11)");
        assertThat(html(send(CHECKOUT, "DOS22", "UNO11").with(auth))).contains("Descuento (DOS22)");
        assertThat(html(send(CHECKOUT, "NOEXISTE", "UNO11").with(auth))).contains(CouponRules.INVALID);
        assertThat(html(send(CHECKOUT, "", "UNO11").with(auth)))
                .contains("$ 20.000,00").doesNotContain("Descuento (");
        assertThat(orderService.count()).isEqualTo(orders);
    }

    @Test
    void theSameCodeWithSpacesConfirmsAndALateDoubleClickCreatesNothing() throws Exception {
        Coupon coupon = coupon("VERANO20", "5000.00");
        coupon.setUsageLimit(1);
        coupons.save(coupon);
        long orders = orderService.count();

        mockMvc.perform(send(CHECKOUT, " verano20 ", "VERANO20").with(auth))
                .andExpect(redirectedUrl(CHECKOUT + "/confirmation"));
        mockMvc.perform(send(CHECKOUT, "VERANO20", "VERANO20").with(auth))
                .andExpect(redirectedUrl("/pasteleria/cart"))
                .andExpect(flash().attribute("cartMessage", "Tu carrito está vacío, no hay nada que confirmar."));

        assertThat(orderService.count()).isEqualTo(orders + 1);
        assertThat(reload(coupon).getUsedCount()).isEqualTo(1);
    }

    @Test
    void theDiscountNowCoversTheTotalWhenConfirming() throws Exception {
        coupon("CUBRE1", "5000.00");
        assertThat(apply("CUBRE1")).contains("Descuento (CUBRE1)");
        product.setProdPrice(new BigDecimal("4000.00"));
        products.save(product);
        long orders = orderService.count();

        assertThat(html(send(CHECKOUT, "CUBRE1", "CUBRE1").with(auth))).contains(CouponRules.COVERS_TOTAL);
        assertThat(orderService.count()).isEqualTo(orders);
    }
}
