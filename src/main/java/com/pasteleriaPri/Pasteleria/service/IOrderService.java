package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderRequestDTO;
import com.pasteleriaPri.Pasteleria.entity.OrderState;

import java.util.List;
import java.util.Optional;

public interface IOrderService {
    OrderDTO createOrder(OrderRequestDTO orderRequestDTO);
    /** Same, applying a coupon when the code is not null. Kept out of OrderRequestDTO so the API cannot send it. */
    OrderDTO createOrder(OrderRequestDTO orderRequestDTO, String couponCode);
    Optional<OrderDTO> findById(Long id);
    List<OrderDTO> findAll();
    List<OrderDTO> findNewestFirst(OrderState state);
    long count();
    void deleteById(Long id);
    List<OrderDTO> findByClientId(Long clientId);
    OrderDTO updateOrderState(Long id, OrderState orderState);
}
