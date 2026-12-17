package com.pasteleriaPri.Pasteleria.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;

// Wrapper types on purpose: ddl-auto=update cannot add NOT NULL columns to existing rows.
@Entity
@Table(name = "coupons")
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
    private Double discountValue;

    // Only for CAPPED_PERCENTAGE.
    private Double maxDiscount;

    private Integer usageLimit;

    // Null = no limit per client.
    private Integer perClientLimit;

    private Integer usedCount;

    // Null = never expires; valid during the whole day otherwise.
    private LocalDate expiresOn;

    private Boolean active;
}
