package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.CartDTO;
import com.pasteleriaPri.Pasteleria.dto.ProductDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CartServiceTest {

    @Mock
    private IProductService productService;

    @InjectMocks
    private CartService cartService;

    private void givenProduct(Long id, BigDecimal price) {
        when(productService.findById(id))
                .thenReturn(Optional.of(ProductDTO.builder().prodPriceDTO(price).build()));
    }

    @Test
    void addingAHugeQuantityTwiceStaysAtTheMaximum() {
        givenProduct(1L, new BigDecimal("10.00"));
        cartService.addProduct(1L, Integer.MAX_VALUE);
        cartService.addProduct(1L, Integer.MAX_VALUE);

        assertThat(cartService.getItemCount()).isEqualTo(100);
        assertThat(cartService.getCart().getTotalDTO()).isEqualTo(new BigDecimal("1000.00"));
    }

    @Test
    void severalAddsDoNotPassTheMaximum() {
        givenProduct(1L, BigDecimal.ONE);
        cartService.addProduct(1L, 60);
        cartService.addProduct(1L, 60);

        assertThat(cartService.getItemCount()).isEqualTo(100);
    }

    @Test
    void getCartAddsDecimalPricesExactly() {
        givenProduct(1L, new BigDecimal("0.10"));
        givenProduct(2L, new BigDecimal("0.20"));
        cartService.addProduct(1L, 1);
        cartService.addProduct(2L, 1);

        CartDTO cart = cartService.getCart();

        assertThat(cart.getTotalDTO()).isEqualTo(new BigDecimal("0.30"));
    }

    @Test
    void getCartGivesZeroForAProductWithoutPrice() {
        givenProduct(1L, null);
        cartService.addProduct(1L, 3);

        CartDTO cart = cartService.getCart();

        assertThat(cart.getItemsDTO().get(0).getSubtotalDTO()).isEqualTo(new BigDecimal("0.00"));
        assertThat(cart.getTotalDTO()).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void getCartGivesZeroWithScaleTwoWhenEmpty() {
        assertThat(cartService.getCart().getTotalDTO()).isEqualTo(new BigDecimal("0.00"));
    }
}
