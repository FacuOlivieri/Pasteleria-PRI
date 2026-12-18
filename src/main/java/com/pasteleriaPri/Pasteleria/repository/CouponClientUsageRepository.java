package com.pasteleriaPri.Pasteleria.repository;

import com.pasteleriaPri.Pasteleria.entity.CouponClientUsage;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CouponClientUsageRepository extends JpaRepository<CouponClientUsage, Long> {

    /** Plain read, for the checkout preview. */
    Optional<CouponClientUsage> findByCouponIdCouponAndClientId(Long couponId, Long clientId);

    /**
     * Only the number, so no entity is cached before {@link #lockUsage}: Hibernate would hand
     * the locked query that stale object back.
     */
    @Query("SELECT u.uses FROM CouponClientUsage u WHERE u.coupon.idCoupon = :couponId AND u.clientId = :clientId")
    Optional<Integer> findUses(@Param("couponId") Long couponId, @Param("clientId") Long clientId);

    /** Locked read, for confirming an order: sees the last committed value. Needs a transaction. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM CouponClientUsage u WHERE u.coupon.idCoupon = :couponId AND u.clientId = :clientId")
    Optional<CouponClientUsage> lockUsage(@Param("couponId") Long couponId, @Param("clientId") Long clientId);
}
