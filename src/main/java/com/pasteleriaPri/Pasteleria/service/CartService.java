package com.pasteleriaPri.Pasteleria.service;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.dto.CartDTO;
import com.pasteleriaPri.Pasteleria.dto.CartItemDTO;
import com.pasteleriaPri.Pasteleria.dto.ProductDTO;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import com.pasteleriaPri.Pasteleria.helpers.Money;
import com.pasteleriaPri.Pasteleria.helpers.Validator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.context.annotation.SessionScope;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


@Service
@SessionScope
public class CartService implements ICartService {

    @Autowired
    private IProductService productService;


    private final Map<Long, Integer> quantitiesByProductId = new LinkedHashMap<>();

    @Override
    public void addProduct(Long productId, Integer quantity) {
        int amount = (quantity == null || quantity < 1) ? 1 : quantity;
        productService.findById(productId);
        // Capped before adding, so the sum cannot overflow into a negative number.
        quantitiesByProductId.merge(productId, Math.min(amount, Validator.MAX_QUANTITY_PER_PRODUCT),
                (current, added) -> Math.min(current + added, Validator.MAX_QUANTITY_PER_PRODUCT));
    }

    @Override
    public void removeProduct(Long productId) {
        quantitiesByProductId.remove(productId);
    }

    @Override
    public void decrementProduct(Long productId) {
        Integer current = quantitiesByProductId.get(productId);
        if (current == null) {
            return;
        }
        if (current <= 1) {
            quantitiesByProductId.remove(productId);
        } else {
            quantitiesByProductId.put(productId, current - 1);
        }
    }

    @Override
    public void clear() {
        quantitiesByProductId.clear();
    }

    @Override
    public CartDTO getCart() {
        List<CartItemDTO> items = new ArrayList<>();

        for (Map.Entry<Long, Integer> entry : quantitiesByProductId.entrySet()) {
            ProductDTO product;
            try {
                product = productService.findById(entry.getKey()).orElse(null);
            } catch (NotFoundException e) {
                continue;
            }
            if (product == null) {
                continue;
            }

            int quantity = entry.getValue();
            BigDecimal unitPrice = product.getProdPriceDTO() != null ? product.getProdPriceDTO() : Money.ZERO;
            BigDecimal subtotal = Money.lineSubtotal(unitPrice, quantity);

            items.add(CartItemDTO.builder()
                    .productDTO(product)
                    .quantityDTO(quantity)
                    .subtotalDTO(subtotal)
                    .build());
        }

        return CartDTO.builder()
                .itemsDTO(items)
                .productBoxesDTO(Collections.emptyList())
                .totalDTO(Money.sum(items.stream().map(CartItemDTO::getSubtotalDTO).toList()))
                .build();
    }

    @Override
    public int getItemCount() {
        return quantitiesByProductId.values().stream().mapToInt(Integer::intValue).sum();
    }
}