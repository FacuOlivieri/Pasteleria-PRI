package com.pasteleriaPri.Pasteleria.repository;

import com.pasteleriaPri.Pasteleria.entity.Coupon;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Optional;

@Repository
public interface CouponRepository extends JpaRepository<Coupon, Long> {

    Optional<Coupon> findByCode(String code);

    boolean existsByCode(String code);

    /** Counts one use only if the coupon is still usable. 0 = it is not (anymore). */
    // Checks and writes in one statement, so simultaneous orders cannot pass the limit.
    // No clearAutomatically: the order being saved still needs its loaded entities.
    @Modifying(flushAutomatically = true)
    @Transactional
    @Query("""
            UPDATE Coupon c
            SET c.usedCount = c.usedCount + 1
            WHERE c.idCoupon = :id
              AND c.active = true
              AND (c.expiresOn IS NULL OR c.expiresOn >= :today)
              AND c.usedCount < c.usageLimit
            """)
    int incrementUsage(@Param("id") Long id, @Param("today") LocalDate today);
}
