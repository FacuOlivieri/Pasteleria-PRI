package com.pasteleriaPri.Pasteleria.repository;

import com.pasteleriaPri.Pasteleria.entity.Coupon;
import com.pasteleriaPri.Pasteleria.entity.CouponClientUsage;
import com.pasteleriaPri.Pasteleria.entity.DiscountType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Coupon queries (spec 005). Deliberately not @Transactional: every read goes to the
 * database, and the update has to bring its own transaction.
 */
@SpringBootTest
@AutoConfigureTestDatabase
@ActiveProfiles("test")
class CouponRepositoryTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);

    @Autowired
    private CouponRepository coupons;
    @Autowired
    private CouponClientUsageRepository usages;
    @Autowired
    private TransactionTemplate transaction;

    private final List<Coupon> savedCoupons = new ArrayList<>();

    @AfterEach
    void deleteSavedData() {
        usages.deleteAll();
        coupons.deleteAll(savedCoupons);
    }

    private Coupon save(String code, int usedCount, boolean active, LocalDate expiresOn) {
        Coupon coupon = coupons.save(new Coupon(null, code, DiscountType.PERCENTAGE, new BigDecimal("10.00"), null,
                2, null, usedCount, expiresOn, active));
        savedCoupons.add(coupon);
        return coupon;
    }

    private int usedCount(Coupon coupon) {
        return coupons.findById(coupon.getIdCoupon()).orElseThrow().getUsedCount();
    }

    @Test
    void findsACouponByItsCode() {
        save("REPOFIND", 0, true, null);

        assertThat(coupons.findByCode("REPOFIND")).isPresent();
        assertThat(coupons.existsByCode("REPOFIND")).isTrue();
        assertThat(coupons.existsByCode("REPONONE")).isFalse();
    }

    @Test
    void incrementCountsAUseWhileThereAreUsesLeft() {
        Coupon open = save("REPOOPEN", 1, true, null);
        Coupon lastDay = save("REPOLAST", 0, true, TODAY);

        assertThat(coupons.incrementUsage(open.getIdCoupon(), TODAY)).isEqualTo(1);
        assertThat(coupons.incrementUsage(lastDay.getIdCoupon(), TODAY)).isEqualTo(1);
        assertThat(usedCount(open)).isEqualTo(2);
    }

    @Test
    void incrementChangesNothingWhenExhaustedInactiveOrExpired() {
        Coupon exhausted = save("REPOFULL", 2, true, null);
        Coupon inactive = save("REPOOFF", 0, false, null);
        Coupon expired = save("REPOOLD", 0, true, TODAY.minusDays(1));

        for (Coupon coupon : List.of(exhausted, inactive, expired)) {
            assertThat(coupons.incrementUsage(coupon.getIdCoupon(), TODAY)).isZero();
            assertThat(usedCount(coupon)).isEqualTo(coupon.getUsedCount());
        }
    }

    @Test
    void findsAndLocksTheUsageRowOfACouponAndClient() {
        Coupon coupon = save("REPOLOCK", 0, true, null);
        usages.save(new CouponClientUsage(null, coupon, 7L, 1));
        Long id = coupon.getIdCoupon();

        assertThat(usages.findByCouponIdCouponAndClientId(id, 7L)).isPresent();
        transaction.executeWithoutResult(status -> {
            assertThat(usages.lockUsage(id, 7L)).isPresent();
            assertThat(usages.lockUsage(id, 8L)).isEmpty();
        });
    }

    @Test
    void rejectsASecondUsageRowForTheSameCouponAndClient() {
        Coupon coupon = save("REPOUNIQ", 0, true, null);
        usages.save(new CouponClientUsage(null, coupon, 7L, 1));

        assertThatThrownBy(() -> usages.save(new CouponClientUsage(null, coupon, 7L, 1)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    /** The panel's switch must not write back the counter it read before an order (RNF-1). */
    @Test
    void switchingACouponKeepsTheUsesCountedMeanwhile() {
        Coupon coupon = save("REPODYN", 0, true, null);
        Long id = coupon.getIdCoupon();

        transaction.executeWithoutResult(status -> {
            Coupon loaded = coupons.findById(id).orElseThrow();
            coupons.incrementUsage(id, TODAY);
            loaded.setActive(false);
        });

        assertThat(usedCount(coupon)).isEqualTo(1);
    }
}
