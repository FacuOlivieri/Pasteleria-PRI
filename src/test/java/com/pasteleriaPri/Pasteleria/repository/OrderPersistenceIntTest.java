package com.pasteleriaPri.Pasteleria.repository;

import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderLineRequestDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderRequestDTO;
import com.pasteleriaPri.Pasteleria.entity.Order;
import com.pasteleriaPri.Pasteleria.entity.OrderProductDetail;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.service.IOrderService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Amounts survive a save and reload with 2 decimals (spec 012, RF-5, RF-18, RNF-3). */
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
@Transactional
class OrderPersistenceIntTest {

    @Autowired private IOrderService orderService;
    @Autowired private OrderRepository orderRepo;
    @Autowired private ProductRepository productRepo;
    @Autowired private EntityManager entityManager;

    @Test
    void aReloadedOrderKeepsExactAmounts() {
        Product ten = saveProduct("0.10");
        Product twenty = saveProduct("0.20");

        OrderDTO created = orderService.createOrder(OrderRequestDTO.builder()
                .recipientNameDTO("Ana").recipientEmailDTO("ana@test.com").recipientPhoneDTO("1550")
                .destinationAddressDTO("Calle 1")
                .productDetailsDTO(List.of(line(ten), line(twenty)))
                .build());

        assertThat(created.getPaymentDTO().getPaymentAmountDTO()).isEqualTo(new BigDecimal("0.30"));

        entityManager.flush();
        entityManager.clear();
        Order reloaded = orderRepo.findById(created.getIdOrderDTO()).orElseThrow();

        assertThat(reloaded.getPayment().getPaymentAmount()).isEqualTo(new BigDecimal("0.30"));
        assertThat(reloaded.getOrderDetails()).extracting(OrderProductDetail::getUnitPrice)
                .containsExactlyInAnyOrder(new BigDecimal("0.10"), new BigDecimal("0.20"));
        assertThat(reloaded.getOrderDetails()).extracting(OrderProductDetail::getSubtotal)
                .containsExactlyInAnyOrder(new BigDecimal("0.10"), new BigDecimal("0.20"));
    }

    private Product saveProduct(String price) {
        return productRepo.save(Product.builder()
                .prodName("Torta " + price).prodDescription("d").prodPrice(new BigDecimal(price)).build());
    }

    private OrderLineRequestDTO line(Product product) {
        return OrderLineRequestDTO.builder().productIdDTO(product.getIdProduct()).quantityDTO(1).build();
    }
}
