package com.pasteleriaPri.Pasteleria.entity;

import java.math.BigDecimal;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "payments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Payment {

    // Argentine banking destination account (CBU) - shared across all payments
    public static final Double CBU_DESTINATION = 0.0;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idPayment;

    @Column(precision = 15, scale = 2)
    private BigDecimal paymentAmount;

    @Enumerated(EnumType.STRING)
    private PaymentType paymentType;

    @OneToOne(mappedBy = "payment")
    private Order order;
}
