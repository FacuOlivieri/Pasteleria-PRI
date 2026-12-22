package com.pasteleriaPri.Pasteleria.service;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderLineRequestDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderPageDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderRequestDTO;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.Order;
import com.pasteleriaPri.Pasteleria.entity.OrderProductDetail;
import com.pasteleriaPri.Pasteleria.entity.OrderState;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.exception.InvalidOrderDataException;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.repository.OrderRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Guards the two things createOrder must never get wrong: the price it charges,
 * and the quantity it multiplies that price by.
 */
@ExtendWith(MockitoExtension.class)
public class OrderServiceTest {

    @Mock
    private OrderRepository orderRepoMock;

    @Mock
    private ClientRepository clientRepoMock;

    @Mock
    private ProductRepository productRepoMock;

    @Mock
    private ICouponService couponServiceMock;

    @InjectMocks
    private OrderService orderService;

    @Captor
    private ArgumentCaptor<Order> orderCaptor;

    /**
     * The one that matters. The request asks for two units of a product the
     * database prices at 18500, so the only correct total is 37000 - and the
     * request has no way to say otherwise, because OrderLineRequestDTO carries
     * no price field at all. If someone ever adds one back and wires it in,
     * this test is what should go red.
     */
    @Test
    void priceComesFromTheProductRowNotTheRequest() {
        Product product = product(1L, "Torta Violeta", new BigDecimal("18500.00"));
        when(productRepoMock.findById(1L)).thenReturn(Optional.of(product));
        when(orderRepoMock.save(any(Order.class))).thenAnswer(call -> call.getArgument(0));

        orderService.createOrder(guestRequest(line(1L, 2)));

        verify(orderRepoMock).save(orderCaptor.capture());
        Order saved = orderCaptor.getValue();
        OrderProductDetail detail = saved.getOrderDetails().get(0);

        assertThat(detail.getUnitPrice()).isEqualByComparingTo("18500.00");
        assertThat(detail.getSubtotal()).isEqualByComparingTo("37000.00");
        assertThat(saved.getPayment().getPaymentAmount()).isEqualByComparingTo("37000.00");
    }

    /** 0.10 + 0.20 is exactly 0.30, and each line keeps the price of its product (spec 012). */
    @Test
    void amountsAreExactAndTheTotalIsTheSumOfTheSubtotals() {
        when(productRepoMock.findById(1L)).thenReturn(Optional.of(product(1L, "Alfajor", new BigDecimal("0.10"))));
        when(productRepoMock.findById(2L)).thenReturn(Optional.of(product(2L, "Masa", new BigDecimal("0.20"))));
        when(orderRepoMock.save(any(Order.class))).thenAnswer(call -> call.getArgument(0));

        orderService.createOrder(guestRequest(line(1L, 1), line(2L, 1)));

        verify(orderRepoMock).save(orderCaptor.capture());
        Order saved = orderCaptor.getValue();
        assertThat(saved.getOrderDetails()).extracting(OrderProductDetail::getUnitPrice)
                .containsExactly(new BigDecimal("0.10"), new BigDecimal("0.20"));
        assertThat(saved.getOrderDetails()).extracting(OrderProductDetail::getSubtotal)
                .containsExactly(new BigDecimal("0.10"), new BigDecimal("0.20"));
        assertThat(saved.getPayment().getPaymentAmount()).isEqualTo(new BigDecimal("0.30"));
    }

    private static final String NO_LINES = "El pedido necesita al menos un producto.";
    private static final String NO_PRODUCT = "Cada línea del pedido necesita un producto.";
    private static final String BAD_QUANTITY = "La cantidad de cada producto debe ser al menos 1.";

    /** Existing products are looked up first (404 wins over 400), so invalid-line tests stub them. */
    private void assertInvalidLine(Long productId, Integer quantity, String message) {
        if (productId != null) {
            lenient().when(productRepoMock.findById(productId))
                    .thenReturn(Optional.of(product(productId, "Torta Violeta", new BigDecimal("18500.00"))));
        }

        InvalidOrderDataException error = assertThrows(InvalidOrderDataException.class,
                () -> orderService.createOrder(guestRequest(line(productId, quantity))));

        assertEquals(message, error.getMessage());
        verify(orderRepoMock, never()).save(any());
    }

    @Test
    void negativeQuantityIsRejected() {
        assertInvalidLine(1L, -5, BAD_QUANTITY);
    }

    @Test
    void zeroQuantityIsRejected() {
        assertInvalidLine(1L, 0, BAD_QUANTITY);
    }

    /** Would be an NPE unboxing the Integer inside the loop, not a clean error. */
    @Test
    void nullQuantityIsRejected() {
        assertInvalidLine(1L, null, BAD_QUANTITY);
    }

    private static final String TOO_MANY = "No se pueden pedir más de 100 unidades de un mismo producto.";

    @Test
    void quantityOverTheMaximumIsRejected() {
        assertInvalidLine(1L, 101, TOO_MANY);
    }

    /** Splitting one product over several lines must not get around the maximum. */
    @Test
    void linesOfTheSameProductAreAddedUpAgainstTheMaximum() {
        when(productRepoMock.findById(1L))
                .thenReturn(Optional.of(product(1L, "Torta Violeta", new BigDecimal("18500.00"))));

        InvalidOrderDataException error = assertThrows(InvalidOrderDataException.class,
                () -> orderService.createOrder(guestRequest(line(1L, 60), line(1L, 41))));

        assertEquals(TOO_MANY, error.getMessage());
        verify(orderRepoMock, never()).save(any());
    }

    /** The running sum itself must not overflow into a negative number. */
    @Test
    void aHugeSecondLineCannotOverflowTheSum() {
        when(productRepoMock.findById(1L))
                .thenReturn(Optional.of(product(1L, "Torta Violeta", new BigDecimal("18500.00"))));

        InvalidOrderDataException error = assertThrows(InvalidOrderDataException.class,
                () -> orderService.createOrder(guestRequest(line(1L, 1), line(1L, Integer.MAX_VALUE))));

        assertEquals(TOO_MANY, error.getMessage());
    }

    @Test
    void theMaximumAppliesToEachProductSeparately() {
        when(productRepoMock.findById(1L))
                .thenReturn(Optional.of(product(1L, "Torta Violeta", new BigDecimal("18500.00"))));
        when(productRepoMock.findById(2L))
                .thenReturn(Optional.of(product(2L, "Alfajor", new BigDecimal("900.00"))));
        when(orderRepoMock.save(any(Order.class))).thenAnswer(call -> call.getArgument(0));

        orderService.createOrder(guestRequest(line(1L, 60), line(1L, 40), line(2L, 100)));

        verify(orderRepoMock).save(any());
    }

    @Test
    void theMaximumItselfIsAccepted() {
        when(productRepoMock.findById(1L))
                .thenReturn(Optional.of(product(1L, "Torta Violeta", new BigDecimal("18500.00"))));
        when(orderRepoMock.save(any(Order.class))).thenAnswer(call -> call.getArgument(0));

        orderService.createOrder(guestRequest(line(1L, 100)));

        verify(orderRepoMock).save(any());
    }

    @Test
    void missingProductIdIsRejected() {
        assertInvalidLine(null, 1, NO_PRODUCT);
    }

    /** A JSON array like [null] must be a clean 400, not an NPE. */
    @Test
    void nullLineIsRejected() {
        OrderRequestDTO request = OrderRequestDTO.builder()
                .productDetailsDTO(Collections.singletonList(null)).build();

        InvalidOrderDataException error = assertThrows(InvalidOrderDataException.class,
                () -> orderService.createOrder(request));

        assertEquals(NO_PRODUCT, error.getMessage());
        verify(orderRepoMock, never()).save(any());
    }

    @Test
    void anOrderWithNoLinesIsRejected() {
        OrderRequestDTO request = OrderRequestDTO.builder()
                .productDetailsDTO(Collections.emptyList())
                .build();

        InvalidOrderDataException error = assertThrows(InvalidOrderDataException.class,
                () -> orderService.createOrder(request));

        assertEquals(NO_LINES, error.getMessage());
        verify(orderRepoMock, never()).save(any());
    }

    @Test
    void nullLineListIsRejected() {
        InvalidOrderDataException error = assertThrows(InvalidOrderDataException.class,
                () -> orderService.createOrder(OrderRequestDTO.builder().build()));

        assertEquals(NO_LINES, error.getMessage());
    }

    /** RF-29: a missing product is a 404 even when another rule of the same order is also broken. */
    @Test
    void missingProductWinsOverInvalidQuantity() {
        when(productRepoMock.findById(1L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class,
                () -> orderService.createOrder(guestRequest(line(1L, 0))));
        verify(orderRepoMock, never()).save(any());
    }

    @Test
    void missingClientIsNotFoundAndNothingIsSaved() {
        when(clientRepoMock.findById(7L)).thenReturn(Optional.empty());
        OrderRequestDTO request = OrderRequestDTO.builder()
                .clientIdDTO(7L)
                .productDetailsDTO(List.of(line(1L, 1)))
                .build();

        assertThrows(NotFoundException.class, () -> orderService.createOrder(request));
        verify(orderRepoMock, never()).save(any());
    }

    @Test
    void findByClientIdOfAMissingClientIsNotFound() {
        when(clientRepoMock.existsById(9L)).thenReturn(false);

        assertThrows(NotFoundException.class, () -> orderService.findByClientId(9L));
        verifyNoInteractions(orderRepoMock);
    }

    @Test
    void findByClientIdOfAClientWithoutOrdersIsEmpty() {
        when(clientRepoMock.existsById(9L)).thenReturn(true);
        when(orderRepoMock.findByClientIdClient(9L)).thenReturn(Collections.emptyList());

        assertTrue(orderService.findByClientId(9L).isEmpty());
    }

    /** Guest checkout: no client id means the order is saved with no client. */
    @Test
    void guestOrderIsSavedWithoutAClient() {
        when(productRepoMock.findById(1L)).thenReturn(Optional.of(product(1L, "Torta Violeta", new BigDecimal("18500.00"))));
        when(orderRepoMock.save(any(Order.class))).thenAnswer(call -> call.getArgument(0));

        orderService.createOrder(guestRequest(line(1L, 1)));

        verify(orderRepoMock).save(orderCaptor.capture());
        assertNull(orderCaptor.getValue().getClient());
        assertEquals(OrderState.confirmation, orderCaptor.getValue().getOrderState());
        verifyNoInteractions(clientRepoMock);
    }

    @Test
    void signedInOrderKeepsItsClient() {
        Client client = Client.builder().idClient(7L).email("facu@example.com").build();
        when(clientRepoMock.findById(7L)).thenReturn(Optional.of(client));
        when(productRepoMock.findById(1L)).thenReturn(Optional.of(product(1L, "Torta Violeta", new BigDecimal("18500.00"))));
        when(orderRepoMock.save(any(Order.class))).thenAnswer(call -> call.getArgument(0));

        OrderRequestDTO request = OrderRequestDTO.builder()
                .clientIdDTO(7L)
                .recipientNameDTO("Facu Olivieri")
                .recipientEmailDTO("facu@test.com").recipientPhoneDTO("1550").destinationAddressDTO("Calle 1")
                .productDetailsDTO(List.of(line(1L, 1)))
                .build();

        orderService.createOrder(request);

        verify(orderRepoMock).save(orderCaptor.capture());
        assertSame(client, orderCaptor.getValue().getClient());
    }

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "orderDate", "idOrder");

    private static Pageable pageAt(int zeroBasedIndex) {
        return PageRequest.of(zeroBasedIndex, OrderService.PAGE_SIZE, NEWEST_FIRST);
    }

    @Test
    void nullStateListsAllNewestFirst() {
        when(orderRepoMock.findAll(pageAt(0))).thenReturn(new PageImpl<>(List.of(order(2L), order(1L))));

        OrderPageDTO result = orderService.findNewestFirst(null, 1);

        assertEquals(List.of(2L, 1L), result.getOrders().stream().map(OrderDTO::getIdOrderDTO).toList());
        verify(orderRepoMock, never()).findByOrderState(any(), any());
    }

    @Test
    void stateFiltersWithTheSameNewestFirstSort() {
        when(orderRepoMock.findByOrderState(OrderState.confirmation, pageAt(0)))
                .thenReturn(new PageImpl<>(List.of(order(5L), order(3L))));

        OrderPageDTO result = orderService.findNewestFirst(OrderState.confirmation, 1);

        assertEquals(List.of(5L, 3L), result.getOrders().stream().map(OrderDTO::getIdOrderDTO).toList());
        verify(orderRepoMock, never()).findAll(any(Pageable.class));
    }

    @Test
    void pageNumbersAreOneBasedAndTotalsAreReported() {
        when(orderRepoMock.findAll(pageAt(2))).thenReturn(new PageImpl<>(List.of(order(1L)), pageAt(2), 41));

        OrderPageDTO result = orderService.findNewestFirst(null, 3);

        assertEquals(3, result.getPage());
        assertEquals(3, result.getTotalPages());
        assertEquals(41L, result.getTotalOrders());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void pageBelowOneIsRejected(int page) {
        assertThatThrownBy(() -> orderService.findNewestFirst(null, page))
                .isInstanceOf(InvalidOrderDataException.class)
                .hasMessage("El número de página debe ser al menos 1.");
        verifyNoInteractions(orderRepoMock);
    }

    /** The database takes the offset as an int, so it must not go past Integer.MAX_VALUE. */
    @Test
    void hugePageDoesNotOverflowTheOffset() {
        ArgumentCaptor<Pageable> asked = ArgumentCaptor.forClass(Pageable.class);
        when(orderRepoMock.findAll(asked.capture())).thenReturn(Page.empty());

        orderService.findNewestFirst(null, Integer.MAX_VALUE);

        assertThat(asked.getValue().getOffset()).isBetween(0L, (long) Integer.MAX_VALUE);
    }

    @Test
    void countDelegatesToTheRepository() {
        when(orderRepoMock.count()).thenReturn(42L);

        assertEquals(42L, orderService.count());
    }

    /////////////////////////////////////// Métodos HELPERS  ///////////////////////////////////////

    private Order order(Long id) {
        Order order = new Order();
        order.setIdOrder(id);
        return order;
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
            "name, null, El nombre de quien recibe es obligatorio.",
            "name, '  ', El nombre de quien recibe es obligatorio.",
            "email, null, El email es obligatorio.",
            "email, ana.example.com, El email no es válido.",
            "phone, '', El teléfono es obligatorio.",
            "address, null, La dirección es obligatoria."})
    void anOrderWithoutDeliveryDataIsRejected(String field, String value, String message) {
        when(productRepoMock.findById(1L))
                .thenReturn(Optional.of(product(1L, "Torta Violeta", new BigDecimal("18500.00"))));
        OrderRequestDTO request = guestRequest(line(1L, 1));
        switch (field) {
            case "name" -> request.setRecipientNameDTO(value);
            case "email" -> request.setRecipientEmailDTO(value);
            case "phone" -> request.setRecipientPhoneDTO(value);
            default -> request.setDestinationAddressDTO(value);
        }

        InvalidOrderDataException error = assertThrows(InvalidOrderDataException.class,
                () -> orderService.createOrder(request, "VERANO20"));

        assertEquals(message, error.getMessage());
        verify(orderRepoMock, never()).save(any());
        verifyNoInteractions(couponServiceMock);
    }

    private OrderRequestDTO guestRequest(OrderLineRequestDTO... lines) {
        return OrderRequestDTO.builder()
                .recipientNameDTO("Ana Perez")
                .recipientEmailDTO("ana@example.com")
                .recipientPhoneDTO("1155667788")
                .destinationAddressDTO("Av. Siempre Viva 742, CP 1425, Buenos Aires")
                .productDetailsDTO(List.of(lines))
                .build();
    }

    private OrderLineRequestDTO line(Long productId, Integer quantity) {
        return OrderLineRequestDTO.builder()
                .productIdDTO(productId)
                .quantityDTO(quantity)
                .build();
    }

    private Product product(Long id, String name, BigDecimal price) {
        return Product.builder()
                .idProduct(id)
                .prodName(name)
                .prodPrice(price)
                .build();
    }

    @Test
    void anOrderWithACouponIsChargedWithTheDiscount() {
        when(clientRepoMock.findById(3L)).thenReturn(Optional.of(Client.builder().idClient(3L).build()));
        when(productRepoMock.findById(1L))
                .thenReturn(Optional.of(product(1L, "Torta Violeta", new BigDecimal("18500.00"))));
        when(couponServiceMock.redeem(org.mockito.ArgumentMatchers.eq("VERANO20"),
                org.mockito.ArgumentMatchers.eq(3L), org.mockito.ArgumentMatchers.eq(new BigDecimal("37000.00")),
                org.mockito.ArgumentMatchers.eq(java.time.LocalDate.now())))
                .thenReturn(new com.pasteleriaPri.Pasteleria.dto.CouponPreviewDTO("VERANO20",
                        new BigDecimal("37000.00"), new BigDecimal("5000.00"), new BigDecimal("32000.00")));
        when(orderRepoMock.save(any(Order.class))).thenAnswer(call -> call.getArgument(0));
        OrderRequestDTO request = guestRequest(line(1L, 2));
        request.setClientIdDTO(3L);

        orderService.createOrder(request, "VERANO20");

        verify(orderRepoMock).save(orderCaptor.capture());
        Order saved = orderCaptor.getValue();
        assertThat(saved.getCouponCode()).isEqualTo("VERANO20");
        assertThat(saved.getSubtotalAmount()).isEqualByComparingTo("37000.00");
        assertThat(saved.getDiscountAmount()).isEqualByComparingTo("5000.00");
        assertThat(saved.getPayment().getPaymentAmount()).isEqualByComparingTo("32000.00");
    }

    @Test
    void anOrderWithoutACouponKeepsTheCouponFieldsEmpty() {
        when(productRepoMock.findById(1L))
                .thenReturn(Optional.of(product(1L, "Torta Violeta", new BigDecimal("18500.00"))));
        when(orderRepoMock.save(any(Order.class))).thenAnswer(call -> call.getArgument(0));

        orderService.createOrder(guestRequest(line(1L, 1)));

        verify(orderRepoMock).save(orderCaptor.capture());
        assertThat(orderCaptor.getValue().getCouponCode()).isNull();
        assertThat(orderCaptor.getValue().getSubtotalAmount()).isNull();
        assertThat(orderCaptor.getValue().getDiscountAmount()).isNull();
        verifyNoInteractions(couponServiceMock);
    }

    @Test
    void aGuestCannotUseACoupon() {
        when(productRepoMock.findById(1L))
                .thenReturn(Optional.of(product(1L, "Torta Violeta", new BigDecimal("18500.00"))));

        assertThatThrownBy(() -> orderService.createOrder(guestRequest(line(1L, 1)), "VERANO20"))
                .isInstanceOf(com.pasteleriaPri.Pasteleria.exception.CouponRejectedException.class)
                .hasMessage(com.pasteleriaPri.Pasteleria.helpers.CouponRules.GUEST);

        verify(orderRepoMock, never()).save(any());
    }
}
