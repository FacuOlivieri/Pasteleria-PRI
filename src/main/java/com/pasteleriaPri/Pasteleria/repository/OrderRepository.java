package com.pasteleriaPri.Pasteleria.repository;

import com.pasteleriaPri.Pasteleria.entity.Order;
import com.pasteleriaPri.Pasteleria.entity.OrderState;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {
    List<Order> findByClientIdClient(Long clientId);
    Page<Order> findByOrderState(OrderState orderState, Pageable pageable);

    boolean existsByClientIdClient(Long clientId);

    boolean existsByOrderDetails_Product_IdProduct(Long productId);

    boolean existsByProductBoxes_IdProductBox(Long productBoxId);
}
