package com.pasteleriaPri.Pasteleria.entity;

import jakarta.persistence.*;
import lombok.*;

/** How many times one client used one coupon. */
@Entity
@Table(name = "coupon_client_usages",
        uniqueConstraints = @UniqueConstraint(columnNames = {"coupon_id", "client_id"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CouponClientUsage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "coupon_id", nullable = false)
    private Coupon coupon;

    // No foreign key to Client on purpose: deleting a client must keep working as today.
    @Column(nullable = false)
    private Long clientId;

    private Integer uses;
}
