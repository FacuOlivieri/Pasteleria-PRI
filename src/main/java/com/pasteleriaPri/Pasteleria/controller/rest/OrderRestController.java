package com.pasteleriaPri.Pasteleria.controller.rest;

import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderPageDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderRequestDTO;
import com.pasteleriaPri.Pasteleria.entity.OrderState;
import com.pasteleriaPri.Pasteleria.exception.ForbiddenException;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import com.pasteleriaPri.Pasteleria.helpers.ApiOwnership;
import com.pasteleriaPri.Pasteleria.service.IOrderService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/pasteleria/order")
public class OrderRestController {

    @Autowired
    private IOrderService orderService;

    @PostMapping("/create")
    public ResponseEntity<OrderDTO> createOrder(@RequestBody OrderRequestDTO orderRequestDTO,
                                                @AuthenticationPrincipal ClientDTO who) {
        // Identity is resolved here, before the service: OrderService and the web checkout know nothing of roles.
        orderRequestDTO.setClientIdDTO(ApiOwnership.clientIdForNewOrder(who, orderRequestDTO.getClientIdDTO()));
        OrderDTO newOrderDTO = orderService.createOrder(orderRequestDTO);
        return ResponseEntity.created(URI.create("/api/pasteleria/order")).body(newOrderDTO);
    }

    @GetMapping("/{id}")
    public ResponseEntity<OrderDTO> getOrderById(@PathVariable Long id, @AuthenticationPrincipal ClientDTO who) {
        OrderDTO order = orderService.findById(id).get();
        // Someone else's order answers exactly like a missing one (RF-17).
        if (!ApiOwnership.canSeeOrder(who, order)) {
            throw new NotFoundException("Order not found");
        }
        return ResponseEntity.ok(order);
    }

    @GetMapping
    public ResponseEntity<OrderPageDTO> getAllOrders(@RequestParam(defaultValue = "1") int page) {
        return ResponseEntity.ok(orderService.findNewestFirst(null, page));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteOrder(@PathVariable Long id) {
        orderService.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/client/{clientId}")
    public ResponseEntity<List<OrderDTO>> getOrdersByClient(@PathVariable Long clientId,
                                                            @AuthenticationPrincipal ClientDTO who) {
        if (!ApiOwnership.canAccessClient(who, clientId)) {
            throw new ForbiddenException("Client " + clientId + " belongs to someone else");
        }
        return ResponseEntity.ok(orderService.findByClientId(clientId));
    }

    @PatchMapping("/{id}/state")
    public ResponseEntity<OrderDTO> updateOrderState(@PathVariable Long id, @RequestParam OrderState orderState) {
        return ResponseEntity.ok(orderService.updateOrderState(id, orderState));
    }
}
