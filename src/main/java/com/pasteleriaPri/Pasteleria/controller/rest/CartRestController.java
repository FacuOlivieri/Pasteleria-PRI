package com.pasteleriaPri.Pasteleria.controller.rest;

import com.pasteleriaPri.Pasteleria.dto.CartDTO;
import com.pasteleriaPri.Pasteleria.service.ICartService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pasteleria/cart")
public class CartRestController {

    @Autowired
    private ICartService cartService;


    @PostMapping("/items/{productId}/increment")
    public ResponseEntity<CartDTO> increment(@PathVariable Long productId) {
        cartService.addProduct(productId, 1);
        return ResponseEntity.ok(cartService.getCart());
    }

    @PostMapping("/items/{productId}/decrement")
    public ResponseEntity<CartDTO> decrement(@PathVariable Long productId) {
        cartService.decrementProduct(productId);
        return ResponseEntity.ok(cartService.getCart());
    }
}
