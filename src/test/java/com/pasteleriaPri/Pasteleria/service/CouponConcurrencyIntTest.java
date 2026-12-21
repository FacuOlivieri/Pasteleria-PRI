package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.OrderLineRequestDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderRequestDTO;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.Coupon;
import com.pasteleriaPri.Pasteleria.entity.DiscountType;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.exception.CouponRejectedException;
import com.pasteleriaPri.Pasteleria.helpers.CouponRules;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.repository.CouponClientUsageRepository;
import com.pasteleriaPri.Pasteleria.repository.CouponRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** Real threads and real commits: no @Transactional here (RF-39, RF-43, RNF-1). */
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class CouponConcurrencyIntTest {

    @Autowired
    private IOrderService orderService;
    @Autowired
    private CouponRepository coupons;
    @Autowired
    private CouponClientUsageRepository usages;
    @Autowired
    private ProductRepository products;
    @Autowired
    private ClientRepository clients;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private TransactionTemplate transaction;

    private final List<Client> savedClients = new ArrayList<>();
    private Product product;
    private Coupon coupon;

    @AfterEach
    void deleteSavedData() {
        for (Long id : jdbc.queryForList("SELECT id_order FROM orders WHERE coupon_code = ?", Long.class,
                coupon.getCode())) {
            orderService.deleteById(id);
        }
        usages.deleteAll();
        coupons.delete(coupons.findById(coupon.getIdCoupon()).orElseThrow());
        clients.deleteAll(savedClients);
        products.delete(product);
    }

    private static String unique() {
        return UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private void given(int usageLimit, Integer perClientLimit) {
        product = products.save(Product.builder().prodName("Torta " + unique()).prodDescription("d")
                .prodPrice(new BigDecimal("10000.00")).build());
        coupon = coupons.save(new Coupon(null, "C" + unique(), DiscountType.FIXED_AMOUNT, new BigDecimal("100.00"),
                null, usageLimit, perClientLimit, 0, null, true));
    }

    private Client client() {
        Client client = new Client();
        client.setEmail(unique() + "@test.com");
        savedClients.add(clients.save(client));
        return client;
    }

    private String order(Client client) {
        try {
            orderService.createOrder(OrderRequestDTO.builder()
                    .clientIdDTO(client.getIdClient())
                    .recipientNameDTO("Ana")
                    .recipientEmailDTO("ana@test.com").recipientPhoneDTO("1550")
                    .destinationAddressDTO("Calle 1")
                    .productDetailsDTO(List.of(OrderLineRequestDTO.builder()
                            .productIdDTO(product.getIdProduct()).quantityDTO(1).build()))
                    .build(), coupon.getCode());
            return "OK";
        } catch (CouponRejectedException e) {
            return e.getMessage();
        }
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }

    /** Releases every order at once and checks that nothing partial was left by the losers. */
    private void race(List<Client> buyers, int winners, String rejection) throws Exception {
        int previous = coupons.findById(coupon.getIdCoupon()).orElseThrow().getUsedCount();
        long payments = count("payments");
        long lines = count("order_detail_products");
        ExecutorService pool = Executors.newFixedThreadPool(buyers.size());
        CountDownLatch ready = new CountDownLatch(buyers.size());
        CountDownLatch start = new CountDownLatch(1);
        List<String> results = new ArrayList<>();
        try {
            List<Future<String>> running = new ArrayList<>();
            for (Client buyer : buyers) {
                running.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return order(buyer);
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            for (Future<String> result : running) {
                results.add(result.get(30, TimeUnit.SECONDS));
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(results).filteredOn("OK"::equals).hasSize(winners);
        assertThat(results).filteredOn(r -> !r.equals("OK")).hasSize(buyers.size() - winners).containsOnly(rejection);
        assertThat(coupons.findById(coupon.getIdCoupon()).orElseThrow().getUsedCount()).isEqualTo(previous + winners);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE coupon_code = ?", Integer.class,
                coupon.getCode())).isEqualTo(previous + winners);
        assertThat(count("payments") - payments).isEqualTo(winners);
        assertThat(count("order_detail_products") - lines).isEqualTo(winners);
    }

    private int usesOf(Client client) {
        return usages.findByCouponIdCouponAndClientId(coupon.getIdCoupon(), client.getIdClient())
                .map(usage -> usage.getUses()).orElse(0);
    }

    @RepeatedTest(5)
    void twoClientsForTheLastUse() throws Exception {
        given(1, null);

        race(List.of(client(), client()), 1, CouponRules.EXHAUSTED);
    }

    @RepeatedTest(5)
    void sameClientTwiceWithOneUsePerClient() throws Exception {
        given(5, 1);
        Client client = client();

        race(List.of(client, client), 1, CouponRules.CLIENT_EXHAUSTED);

        assertThat(usesOf(client)).isEqualTo(1);
    }

    @RepeatedTest(5)
    void sameClientTwiceWhenBothLimitsRunOutReportsTheTotal() throws Exception {
        given(1, 1);
        Client client = client();

        race(List.of(client, client), 1, CouponRules.EXHAUSTED);

        assertThat(usesOf(client)).isEqualTo(1);
    }

    @RepeatedTest(5)
    void tenBuyersForThreeUses() throws Exception {
        given(3, null);
        List<Client> buyers = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            buyers.add(client());
        }

        race(buyers, 3, CouponRules.EXHAUSTED);
    }

    /** The order reads an active coupon, waits on the row lock and must see it was switched off. */
    @Test
    void deactivatedWhileTheOrderIsBeingConfirmed() throws Exception {
        given(5, null);
        Client client = client();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<String> result = transaction.execute(status -> {
                jdbc.update("UPDATE coupons SET active = FALSE WHERE id_coupon = ?", coupon.getIdCoupon());
                Future<String> pending = pool.submit(() -> order(client));
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
                assertThat(pending.isDone()).as("the order waits for the row").isFalse();
                return pending;
            });

            assertThat(result.get(30, TimeUnit.SECONDS)).isEqualTo(CouponRules.INVALID);
        } finally {
            pool.shutdownNow();
        }
        assertThat(coupons.findById(coupon.getIdCoupon()).orElseThrow().getUsedCount()).isZero();
    }

    /** The usage row already exists, so the order has read it before locking it. */
    @RepeatedTest(5)
    void sameClientTwiceForTheirLastUseAfterAnEarlierOne() throws Exception {
        given(5, 2);
        Client client = client();
        assertThat(order(client)).isEqualTo("OK");

        race(List.of(client, client), 1, CouponRules.CLIENT_EXHAUSTED);

        assertThat(usesOf(client)).isEqualTo(2);
    }
}
