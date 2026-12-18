package com.pasteleriaPri.Pasteleria.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Entity
@Table(name = "orders")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idOrder;

    // Only filled when a coupon was used; the discounted total is the payment amount.
    private String couponCode;

    @Column(precision = 15, scale = 2)
    private BigDecimal subtotalAmount;

    @Column(precision = 15, scale = 2)
    private BigDecimal discountAmount;

    private String destinationAddress;
    private Boolean isPaid;
    private LocalDate orderDate;

    // Who receives this order, kept on the order itself rather than read back
    // through the client. A guest checkout has no Client row at all, and for a
    // signed-in buyer these are a snapshot: editing the account later must not
    // rewrite where a past order was already sent.
    private String recipientName;
    private String recipientEmail;
    private String recipientPhone;

    @Enumerated(EnumType.STRING)
    private OrderState orderState;

    // Nullable on purpose: guest orders have no account behind them.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "client_id")
    private Client client;

    @OneToOne(cascade = CascadeType.ALL)
    @JoinColumn(name = "payment_id")
    private Payment payment;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<OrderProductDetail> orderDetails;

    @ManyToMany
    @JoinTable(
            name = "order_product_boxes",
            joinColumns = @JoinColumn(name = "order_id"),
            inverseJoinColumns = @JoinColumn(name = "product_box_id")
    )
    private List<ProductBox> productBoxes;
}
