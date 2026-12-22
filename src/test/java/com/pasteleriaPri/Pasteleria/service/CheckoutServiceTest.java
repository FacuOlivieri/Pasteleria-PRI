package com.pasteleriaPri.Pasteleria.service;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.dto.CartDTO;
import com.pasteleriaPri.Pasteleria.dto.CartItemDTO;
import com.pasteleriaPri.Pasteleria.dto.CheckoutFormDTO;
import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderRequestDTO;
import com.pasteleriaPri.Pasteleria.dto.ProductDTO;
import com.pasteleriaPri.Pasteleria.exception.CouponRejectedException;
import com.pasteleriaPri.Pasteleria.exception.InvalidOrderDataException;
import com.pasteleriaPri.Pasteleria.helpers.CouponRules;
import jakarta.mail.MessagingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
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
    private IOrderService orderServiceMock;

    @Mock
    private IEmailService emailServiceMock;

    @Mock
    private ICouponService couponServiceMock;

    @InjectMocks
    private CheckoutService checkoutService;

    @BeforeEach
    void allowOneOrderEmailPerHour() {
        checkoutService.setMaxOrderEmailsPerHour(1);
    }

    @Test
    void orderOverTheEmailLimitIsSavedWithoutEmails() {
        checkoutService.setMaxOrderEmailsPerHour(0);
        OrderDTO savedOrder = OrderDTO.builder().idOrderDTO(1L).build();
        when(cartServiceMock.getCart()).thenReturn(nonEmptyCart());
        when(orderServiceMock.createOrder(any(OrderRequestDTO.class))).thenReturn(savedOrder);

        OrderDTO result = checkoutService.placeOrder(form(), null);

        assertEquals(savedOrder, result);
        verify(cartServiceMock).clear();
        verifyNoInteractions(emailServiceMock);
    }

    @Test
    void placeOrderSendsBothConfirmationEmails() throws MessagingException {
        OrderDTO savedOrder = OrderDTO.builder().idOrderDTO(1L).build();
        when(cartServiceMock.getCart()).thenReturn(nonEmptyCart());
        when(orderServiceMock.createOrder(any(OrderRequestDTO.class))).thenReturn(savedOrder);

        checkoutService.placeOrder(form(), null);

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

        OrderDTO result = assertDoesNotThrow(() -> checkoutService.placeOrder(form(), null));

        assertEquals(savedOrder, result);
        verify(cartServiceMock).clear();
    }

    @Test
    void guestOrderHasNoClient() {
        when(cartServiceMock.getCart()).thenReturn(nonEmptyCart());
        when(orderServiceMock.createOrder(any(OrderRequestDTO.class))).thenReturn(OrderDTO.builder().idOrderDTO(1L).build());

        checkoutService.placeOrder(form(), null);

        assertNull(savedRequest().getClientIdDTO());
    }

    @Test
    void signedInOrderCarriesTheClientId() {
        when(cartServiceMock.getCart()).thenReturn(nonEmptyCart());
        when(orderServiceMock.createOrder(any(OrderRequestDTO.class))).thenReturn(OrderDTO.builder().idOrderDTO(1L).build());

        checkoutService.placeOrder(form(), account());

        assertEquals(7L, savedRequest().getClientIdDTO());
    }

    @Test
    void prefillWithoutClientIsAnEmptyForm() {
        CheckoutFormDTO form = checkoutService.prefillForm(null);

        assertNotNull(form);
        assertNull(form.getRecipientEmailDTO());
    }

    @Test
    void prefillWithClientSeedsTheRecipientFromTheAccount() {
        CheckoutFormDTO form = checkoutService.prefillForm(account());

        assertEquals("Ana Perez", form.getRecipientNameDTO());
        assertEquals("ana@example.com", form.getRecipientEmailDTO());
        assertEquals("Av. Siempre Viva 742", form.getStreetDTO());
    }

    @ParameterizedTest
    @CsvSource({"street, La dirección es obligatoria.", "postalCode, El código postal es obligatorio.",
            "city, La ciudad es obligatoria."})
    void anIncompleteAddressCreatesNothing(String field, String message) {
        when(cartServiceMock.getCart()).thenReturn(nonEmptyCart());
        CheckoutFormDTO form = form();
        switch (field) {
            case "street" -> form.setStreetDTO(" ");
            case "postalCode" -> form.setPostalCodeDTO(null);
            default -> form.setCityDTO("");
        }

        InvalidOrderDataException error = assertThrows(InvalidOrderDataException.class,
                () -> checkoutService.placeOrder(form, null));

        assertEquals(message, error.getMessage());
        verifyNoInteractions(orderServiceMock);
        verify(cartServiceMock, never()).clear();
    }

    /////////////////////////////////////// Métodos HELPERS  ///////////////////////////////////////

    private OrderRequestDTO savedRequest() {
        ArgumentCaptor<OrderRequestDTO> captor = ArgumentCaptor.forClass(OrderRequestDTO.class);
        verify(orderServiceMock).createOrder(captor.capture());
        return captor.getValue();
    }

    private ClientDTO account() {
        return ClientDTO.builder().idClientDTO(7L).usernameDTO("Ana").surnameDTO("Perez")
                .emailDTO("ana@example.com").phoneDTO("1155667788")
                .addressDTO("Av. Siempre Viva 742").cityDTO("Buenos Aires").build();
    }

    private CartDTO nonEmptyCart() {
        return CartDTO.builder()
                .itemsDTO(List.of(CartItemDTO.builder()
                        .productDTO(ProductDTO.builder().idProductDTO(1L).build())
                        .quantityDTO(1)
                        .subtotalDTO(new BigDecimal("18500.00"))
                        .build()))
                .build();
    }

    private CheckoutFormDTO form() {
        return CheckoutFormDTO.builder()
                .recipientNameDTO("Ana Perez")
                .recipientEmailDTO("ana@example.com")
                .recipientPhoneDTO("1155667788")
                .streetDTO("Av. Siempre Viva 742")
                .postalCodeDTO("1425")
                .cityDTO("Buenos Aires")
                .build();
    }

    private static final ClientDTO BUYER = ClientDTO.builder().idClientDTO(3L).build();

    @Test
    void aGuestCannotPreviewACoupon() {
        CouponRejectedException e = assertThrows(CouponRejectedException.class,
                () -> checkoutService.previewCoupon("VERANO20", null));

        assertEquals(CouponRules.GUEST, e.getMessage());
    }

    @Test
    void previewUsesTheCartTotal() {
        CartDTO cart = nonEmptyCart();
        cart.setTotalDTO(new BigDecimal("40000.00"));
        when(cartServiceMock.getCart()).thenReturn(cart);

        checkoutService.previewCoupon("verano20", BUYER);

        verify(couponServiceMock).preview("verano20", 3L, new BigDecimal("40000.00"), LocalDate.now());
    }

    @Test
    void aGuestWithACodeCreatesNothing() {
        when(cartServiceMock.getCart()).thenReturn(nonEmptyCart());
        CheckoutFormDTO typed = form();
        typed.setCouponDTO("VERANO20");
        CheckoutFormDTO applied = form();
        applied.setAppliedCouponDTO("VERANO20");

        assertThrows(CouponRejectedException.class, () -> checkoutService.placeOrder(typed, null));
        assertThrows(CouponRejectedException.class, () -> checkoutService.placeOrder(applied, null));

        verifyNoInteractions(orderServiceMock);
        verify(cartServiceMock, never()).clear();
    }

    @Test
    void theAppliedCouponReachesTheOrderAndAFailedEmailDoesNotBreakIt() throws MessagingException {
        OrderDTO savedOrder = OrderDTO.builder().idOrderDTO(1L).build();
        when(cartServiceMock.getCart()).thenReturn(nonEmptyCart());
        when(orderServiceMock.createOrder(any(OrderRequestDTO.class), eq("VERANO20"))).thenReturn(savedOrder);
        doThrow(new MessagingException("SMTP is down"))
                .when(emailServiceMock).sendOrderConfirmationToShop(any(OrderDTO.class));
        CheckoutFormDTO form = form();
        form.setAppliedCouponDTO("VERANO20");

        assertEquals(savedOrder, checkoutService.placeOrder(form, BUYER));
    }

    @Test
    void aRejectedCouponKeepsTheCartAndSendsNothing() {
        when(cartServiceMock.getCart()).thenReturn(nonEmptyCart());
        when(orderServiceMock.createOrder(any(OrderRequestDTO.class), eq("VERANO20")))
                .thenThrow(new CouponRejectedException(CouponRules.EXHAUSTED));
        CheckoutFormDTO form = form();
        form.setAppliedCouponDTO("VERANO20");

        assertThrows(CouponRejectedException.class, () -> checkoutService.placeOrder(form, BUYER));

        verify(cartServiceMock, never()).clear();
        verifyNoInteractions(emailServiceMock);
    }
}
