package com.pasteleriaPri.Pasteleria.controller.web;

import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderLineRequestDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderRequestDTO;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.Coupon;
import com.pasteleriaPri.Pasteleria.entity.DiscountType;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.repository.CouponRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import com.pasteleriaPri.Pasteleria.service.ICouponService;
import com.pasteleriaPri.Pasteleria.service.IOrderService;
import com.pasteleriaPri.Pasteleria.support.TestAuth;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** Subtotal and discount in the panel detail and both confirmation emails (RF-42). */
@AutoConfigureMockMvc
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
@Transactional
class OrderCouponDisplayIntTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private TemplateEngine templateEngine;
    @Autowired
    private IOrderService orderService;
    @Autowired
    private ICouponService couponService;
    @Autowired
    private CouponRepository coupons;
    @Autowired
    private ProductRepository products;
    @Autowired
    private ClientRepository clients;

    private OrderDTO order(String couponCode) {
        Product product = products.save(Product.builder().prodName("Torta").prodDescription("d")
                .prodPrice(new BigDecimal("20000.00")).build());
        Client client = clients.save(Client.builder().email("display" + couponCode + "@test.com").build());
        return orderService.createOrder(OrderRequestDTO.builder()
                .clientIdDTO(client.getIdClient())
                .recipientNameDTO("Ana")
                .recipientEmailDTO("ana@test.com").recipientPhoneDTO("1550")
                .destinationAddressDTO("Calle 1")
                .productDetailsDTO(List.of(OrderLineRequestDTO.builder()
                        .productIdDTO(product.getIdProduct()).quantityDTO(1).build()))
                .build(), couponCode);
    }

    /** The panel detail and the two emails, as text. */
    private List<String> views(OrderDTO order) throws Exception {
        Context context = new Context();
        context.setVariable("order", order);
        return List.of(
                mockMvc.perform(get("/pasteleria/admin/order/" + order.getIdOrderDTO()).with(TestAuth.admin()))
                        .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8),
                templateEngine.process("email/order-confirmation-shop", context),
                templateEngine.process("email/order-confirmation-client", context));
    }

    @Test
    void anOrderWithACouponShowsTheBreakdownEvenAfterTheCouponIsSwitchedOff() throws Exception {
        Coupon coupon = coupons.save(new Coupon(null, "VERANO20", DiscountType.FIXED_AMOUNT,
                new BigDecimal("5000.00"), null, 5, null, 0, null, true));
        OrderDTO order = order("VERANO20");
        couponService.deactivate(coupon.getIdCoupon());

        assertThat(views(order)).allSatisfy(view -> assertThat(view)
                .contains("Subtotal", "$ 20.000,00", "Descuento (VERANO20)", "$ 5.000,00", "$ 15.000,00"));
    }

    @Test
    void anOrderWithoutACouponShowsNoExtraLines() throws Exception {
        assertThat(views(order(null))).allSatisfy(view -> assertThat(view)
                .contains("$ 20.000,00").doesNotContain("Descuento"));
    }
}
