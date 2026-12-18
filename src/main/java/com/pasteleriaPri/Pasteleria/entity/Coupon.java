package com.pasteleriaPri.Pasteleria.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.DynamicUpdate;

import java.math.BigDecimal;
import java.time.LocalDate;

// Wrapper types on purpose: ddl-auto=update cannot add NOT NULL columns to existing rows.
@Entity
@Table(name = "coupons")
// Only changed columns are written: switching a coupon must not overwrite usedCount.
@DynamicUpdate
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Coupon {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idCoupon;

    // Stored normalized (trimmed, upper case).
    @Column(unique = true, nullable = false, length = 20)
    private String code;

    @Enumerated(EnumType.STRING)
    private DiscountType discountType;

    // Percentage or fixed amount, depending on the type.
    @Column(precision = 10, scale = 2)
    private BigDecimal discountValue;

    // Only for CAPPED_PERCENTAGE.
    @Column(precision = 10, scale = 2)
    private BigDecimal maxDiscount;

    private Integer usageLimit;

    // Null = no limit per client.
    private Integer perClientLimit;

    private Integer usedCount;

    // Null = never expires; valid during the whole day otherwise.
    private LocalDate expiresOn;

    private Boolean active;
}
