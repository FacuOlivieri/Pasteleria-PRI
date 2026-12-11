package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.CartDTO;
import com.pasteleriaPri.Pasteleria.dto.CartItemDTO;
import com.pasteleriaPri.Pasteleria.dto.CheckoutFormDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderRequestDTO;
import com.pasteleriaPri.Pasteleria.dto.ProductDTO;
import jakarta.mail.MessagingException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * placeOrder's one real risk: sending the confirmation emails happens after
 * the order is already saved and the cart already cleared, and must never be
 * able to undo either of those or surface as a checkout failure.
 */
@ExtendWith(MockitoExtension.class)
public class CheckoutServiceTest {

    @Mock
    private ICartService cartServiceMock;

    @Mock
    private IClientService clientServiceMock;

    @Mock
    private IOrderService orderServiceMock;

    @Mock
    private IEmailService emailServiceMock;

    @InjectMocks
    private CheckoutService checkoutService;

    @Test
    void placeOrderSendsBothConfirmationEmails() throws MessagingException {
        OrderDTO savedOrder = OrderDTO.builder().idOrderDTO(1L).build();
        when(cartServiceMock.getCart()).thenReturn(nonEmptyCart());
        when(orderServiceMock.createOrder(any(OrderRequestDTO.class))).thenReturn(savedOrder);

        checkoutService.placeOrder(form());

        verify(emailServiceMock).sendOrderConfirmationToShop(savedOrder);
        verify(emailServiceMock).sendOrderConfirmationToClient(savedOrder);
        verify(cartServiceMock).clear();
    }

    /**
     * The order was already saved and the cart already cleared before this
     * throws. If the exception escaped placeOrder, checkout would show the
     * buyer an error page for a purchase that actually went through.
     */
    @Test
    void emailFailureDoesNotBreakCheckout() throws MessagingException {
        OrderDTO savedOrder = OrderDTO.builder().idOrderDTO(1L).build();
        when(cartServiceMock.getCart()).thenReturn(nonEmptyCart());
        when(orderServiceMock.createOrder(any(OrderRequestDTO.class))).thenReturn(savedOrder);
        doThrow(new MessagingException("SMTP is down"))
                .when(emailServiceMock).sendOrderConfirmationToShop(any(OrderDTO.class));

        OrderDTO result = assertDoesNotThrow(() -> checkoutService.placeOrder(form()));

        assertEquals(savedOrder, result);
        verify(cartServiceMock).clear();
    }

    /////////////////////////////////////// Métodos HELPERS  ///////////////////////////////////////

    private CartDTO nonEmptyCart() {
        return CartDTO.builder()
                .itemsDTO(List.of(CartItemDTO.builder()
                        .productDTO(ProductDTO.builder().idProductDTO(1L).build())
                        .quantityDTO(1)
                        .subtotalDTO(18500.0)
                        .build()))
                .build();
    }

    private CheckoutFormDTO form() {
        return CheckoutFormDTO.builder()
                .recipientNameDTO("Ana Perez")
                .recipientEmailDTO("ana@example.com")
                .recipientPhoneDTO("1155667788")
                .streetDTO("Av. Siempre Viva 742")
                .cityDTO("Buenos Aires")
                .build();
    }
}
