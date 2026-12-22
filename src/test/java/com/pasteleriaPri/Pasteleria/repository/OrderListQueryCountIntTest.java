package com.pasteleriaPri.Pasteleria.repository;

import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderPageDTO;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.Order;
import com.pasteleriaPri.Pasteleria.entity.OrderProductDetail;
import com.pasteleriaPri.Pasteleria.entity.OrderState;
import com.pasteleriaPri.Pasteleria.entity.Payment;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.service.IOrderService;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Listing a page of orders must cost the same number of queries whatever the number of orders on it. */
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
@Transactional
class OrderListQueryCountIntTest {

    /** Spring Data skips the total count when page 1 is not full, so only the page of 20 pays for it. */
    private static final long TOTAL_COUNT_QUERY = 1;

    @Autowired private IOrderService orderService;
    @Autowired private OrderRepository orderRepo;
    @Autowired private EntityManager entityManager;

    private Statistics statistics;
    private boolean wereEnabled;

    @BeforeEach
    void setUp() {
        orderRepo.deleteAll();
        statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        wereEnabled = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
    }

    @AfterEach
    void restoreStatistics() {
        statistics.setStatisticsEnabled(wereEnabled);
    }

    @ParameterizedTest
    @NullSource
    @EnumSource(names = "confirmation")
    void queriesDoNotGrowWithTheNumberOfOrders(OrderState state) {
        saveOrders(2);
        long withTwo = queriesToList(state, 2);

        saveOrders(18);
        long withTwenty = queriesToList(state, 20);

        assertThat(withTwenty - TOTAL_COUNT_QUERY).isEqualTo(withTwo);
    }

    private long queriesToList(OrderState state, int expectedOrders) {
        entityManager.flush();
        entityManager.clear();
        statistics.clear();

        OrderPageDTO page = orderService.findNewestFirst(state, 1);
        long queries = statistics.getPrepareStatementCount();

        // Without this, relations that were never loaded would look like a cheap listing.
        assertThat(page.getOrders()).hasSize(expectedOrders).allSatisfy(OrderListQueryCountIntTest::isComplete);
        return queries;
    }

    private static void isComplete(OrderDTO order) {
        assertThat(order.getClientDTO()).isNotNull();
        assertThat(order.getPaymentDTO()).isNotNull();
        assertThat(order.getOrderDetailsDTO()).hasSize(1);
    }

    /** Nothing is shared between orders: a shared client or product would hide one query per order. */
    private void saveOrders(int howMany) {
        for (int i = 0; i < howMany; i++) {
            Client client = Client.builder().username("Ana").email(UUID.randomUUID() + "@test.com").build();
            Product product = Product.builder().prodName("Torta").prodPrice(BigDecimal.TEN).build();
            entityManager.persist(client);
            entityManager.persist(product);

            Payment payment = new Payment();
            payment.setPaymentAmount(BigDecimal.TEN);

            Order order = new Order();
            order.setOrderDate(LocalDate.of(2026, 3, 1));
            order.setOrderState(OrderState.confirmation);
            order.setClient(client);
            order.setPayment(payment);
            order.setOrderDetails(List.of(OrderProductDetail.builder().order(order).product(product)
                    .quantity(1).unitPrice(BigDecimal.TEN).subtotal(BigDecimal.TEN).build()));
            entityManager.persist(order);
        }
    }
}
