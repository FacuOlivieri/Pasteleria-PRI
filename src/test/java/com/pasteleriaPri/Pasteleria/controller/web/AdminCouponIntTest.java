package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.entity.Coupon;
import com.pasteleriaPri.Pasteleria.entity.DiscountType;
import com.pasteleriaPri.Pasteleria.helpers.CouponRules;
import com.pasteleriaPri.Pasteleria.repository.CouponRepository;
import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
@Transactional
class AdminCouponIntTest {

    private static final String LIST = "/pasteleria/admin/coupon";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CouponRepository couponRepository;

    private static MockHttpServletRequestBuilder create(String code, String type, String value) {
        return post(LIST).with(TestAuth.admin()).with(csrf())
                .param("codeDTO", code).param("typeDTO", type).param("valueDTO", value)
                .param("capDTO", "").param("usageLimitDTO", "10")
                .param("perClientLimitDTO", "").param("expiresOnDTO", "");
    }

    private String html(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private Coupon stored(String code, LocalDate expiresOn) {
        return couponRepository.save(new Coupon(null, code, DiscountType.FIXED_AMOUNT, new BigDecimal("5000.00"),
                null, 10, null, 0, expiresOn, true));
    }

    @Test
    void formHasTheSevenFieldsWithLabels() throws Exception {
        String page = html(get(LIST + "/new").with(TestAuth.admin()));

        for (String field : new String[]{"codeDTO", "typeDTO", "valueDTO", "capDTO", "usageLimitDTO",
                "perClientLimitDTO", "expiresOnDTO"}) {
            assertThat(page).contains("name=\"" + field + "\"").contains("for=\"" + field + "\"");
        }
    }

    @Test
    void createRedirectsToTheListWithANotice() throws Exception {
        mockMvc.perform(create("verano20", "PERCENTAGE", "20"))
                .andExpect(redirectedUrl(LIST))
                .andExpect(flash().attribute("adminMessage", "Cupón creado."));

        assertThat(couponRepository.findByCode("VERANO20")).isPresent();
    }

    @Test
    void invalidFormShowsEveryMessageInOrderAndKeepsWhatWasTyped() throws Exception {
        String page = html(create("a!", "OTRO", "abc").param("x", "x"));

        assertThat(page).contains("role=\"alert\"").contains("value=\"a!\"").contains("value=\"abc\"");
        assertThat(page.indexOf(CouponRules.CODE_FORMAT)).isPositive()
                .isLessThan(page.indexOf(CouponRules.TYPE_REQUIRED));
    }

    @Test
    void duplicatedCodeAndUnreadableDateAreReported() throws Exception {
        stored("VERANO20", null);

        assertThat(html(create("verano20", "PERCENTAGE", "20"))).contains(CouponRules.CODE_TAKEN);
        assertThat(html(post(LIST).with(TestAuth.admin()).with(csrf()).param("codeDTO", "OTRO1")
                .param("typeDTO", "PERCENTAGE").param("valueDTO", "20").param("usageLimitDTO", "1")
                .param("expiresOnDTO", "abc"))).contains(CouponRules.EXPIRY_INVALID);
    }

    @Test
    void anAmountWithThreeDecimalsIsNotSaved() throws Exception {
        String page = html(create("FIJO1", "FIXED_AMOUNT", "100.555"));

        assertThat(page).contains(CouponRules.AMOUNT_DECIMALS).contains("value=\"100.555\"");
        assertThat(couponRepository.findByCode("FIJO1")).isEmpty();
    }

    @Test
    void onlyAdminsReachTheForm() throws Exception {
        for (RequestPostProcessor who : new RequestPostProcessor[]{TestAuth.client(), TestAuth.noRole()}) {
            mockMvc.perform(get(LIST + "/new").with(who)).andExpect(status().isForbidden());
            mockMvc.perform(post(LIST).with(who).with(csrf())).andExpect(status().isForbidden());
        }
        mockMvc.perform(get(LIST + "/new")).andExpect(status().is3xxRedirection());
        mockMvc.perform(post(LIST).with(csrf())).andExpect(status().is3xxRedirection());
        mockMvc.perform(post(LIST).with(TestAuth.admin())).andExpect(status().isForbidden());
    }

    @Test
    void emptyListSaysSo() throws Exception {
        couponRepository.deleteAll();

        assertThat(html(get(LIST).with(TestAuth.admin()))).contains("Todavía no hay cupones.");
    }

    @Test
    void listShowsEveryColumn() throws Exception {
        stored("VIEJO1", LocalDate.of(2020, 1, 31));

        assertThat(html(get(LIST).with(TestAuth.admin())))
                .contains("VIEJO1", "Monto fijo", "$ 5.000,00", "—", "0 de 10", "31/01/2020", "Vencido");
    }

    @Test
    void deactivateAndActivate() throws Exception {
        Coupon coupon = stored("PROMO1", null);
        String path = LIST + "/" + coupon.getIdCoupon();

        mockMvc.perform(post(path + "/deactivate").with(TestAuth.admin()).with(csrf()))
                .andExpect(redirectedUrl(LIST))
                .andExpect(flash().attribute("adminMessage", "Cupón desactivado."));
        assertThat(html(get(LIST).with(TestAuth.admin()))).contains("Desactivado");

        mockMvc.perform(post(path + "/activate").with(TestAuth.admin()).with(csrf()))
                .andExpect(flash().attribute("adminMessage", "Cupón activado."));
        assertThat(coupon.getActive()).isTrue();
    }

    @Test
    void thereIsNoEditNorDelete() throws Exception {
        String path = LIST + "/" + stored("PROMO2", null).getIdCoupon();

        for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[]{
                get(path + "/edit"), post(path + "/delete").with(csrf())}) {
            int code = mockMvc.perform(request.with(TestAuth.admin())).andReturn().getResponse().getStatus();
            assertThat(code).isIn(404, 405);
        }
    }

    @Test
    void dashboardLinksToTheCoupons() throws Exception {
        assertThat(html(get("/pasteleria/admin").with(TestAuth.admin()))).contains("href=\"" + LIST + "\"");
    }

    @Test
    void thePanelKeepsTheAdminHeader() throws Exception {
        for (String path : new String[]{LIST, LIST + "/new"}) {
            mockMvc.perform(get(path).with(TestAuth.admin()))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.model()
                            .attribute("isAdmin", true));
        }
    }

    /** number inputs: the browser always sends a dot, whatever the language shows. */
    @Test
    void amountsAreNumberInputsAndTheCodeIsNeverCut() throws Exception {
        String page = html(get(LIST + "/new").with(TestAuth.admin()));

        assertThat(page).containsPattern("type=\"number\"[^>]*name=\"valueDTO\"")
                .containsPattern("type=\"number\"[^>]*name=\"capDTO\"")
                .doesNotContain("maxlength=\"20\"");
    }
}
