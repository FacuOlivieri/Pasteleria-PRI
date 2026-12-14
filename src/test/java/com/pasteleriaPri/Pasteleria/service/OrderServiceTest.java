package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderLineRequestDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderRequestDTO;
import com.pasteleriaPri.Pasteleria.entity.Client;
import com.pasteleriaPri.Pasteleria.entity.Order;
import com.pasteleriaPri.Pasteleria.entity.OrderProductDetail;
import com.pasteleriaPri.Pasteleria.entity.OrderState;
import com.pasteleriaPri.Pasteleria.entity.Product;
import com.pasteleriaPri.Pasteleria.exception.InvalidOrderDataException;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.repository.OrderRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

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
        Product product = product(1L, "Torta Violeta", 18500.0);
        when(productRepoMock.findById(1L)).thenReturn(Optional.of(product));
        when(orderRepoMock.save(any(Order.class))).thenAnswer(call -> call.getArgument(0));

        orderService.createOrder(guestRequest(line(1L, 2)));

        verify(orderRepoMock).save(orderCaptor.capture());
        Order saved = orderCaptor.getValue();
        OrderProductDetail detail = saved.getOrderDetails().get(0);

        assertEquals(18500.0, detail.getUnitPrice());
        assertEquals(37000.0, detail.getSubtotal());
        assertEquals(37000.0, saved.getPayment().getPaymentAmount());
    }

    @Test
    void negativeQuantityIsRejected() {
        InvalidOrderDataException error = assertThrows(InvalidOrderDataException.class,
                () -> orderService.createOrder(guestRequest(line(1L, -5))));

        assertTrue(error.getMessage().contains("at least 1"));
        // Rejected before anything is looked up, let alone saved.
        verifyNoInteractions(productRepoMock);
        verifyNoInteractions(orderRepoMock);
    }

    @Test
    void zeroQuantityIsRejected() {
        assertThrows(InvalidOrderDataException.class,
                () -> orderService.createOrder(guestRequest(line(1L, 0))));
    }

    /** Would be an NPE unboxing the Integer inside the loop, not a clean error. */
    @Test
    void nullQuantityIsRejected() {
        assertThrows(InvalidOrderDataException.class,
                () -> orderService.createOrder(guestRequest(line(1L, null))));
    }

    @Test
    void missingProductIdIsRejected() {
        assertThrows(InvalidOrderDataException.class,
                () -> orderService.createOrder(guestRequest(line(null, 1))));
    }

    @Test
    void anOrderWithNoLinesIsRejected() {
        OrderRequestDTO request = OrderRequestDTO.builder()
                .productDetailsDTO(Collections.emptyList())
                .build();

        assertThrows(InvalidOrderDataException.class, () -> orderService.createOrder(request));
    }

    @Test
    void nullLineListIsRejected() {
        assertThrows(InvalidOrderDataException.class,
                () -> orderService.createOrder(OrderRequestDTO.builder().build()));
    }

    /** Guest checkout: no client id means the order is saved with no client. */
    @Test
    void guestOrderIsSavedWithoutAClient() {
        when(productRepoMock.findById(1L)).thenReturn(Optional.of(product(1L, "Torta Violeta", 18500.0)));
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
        when(productRepoMock.findById(1L)).thenReturn(Optional.of(product(1L, "Torta Violeta", 18500.0)));
        when(orderRepoMock.save(any(Order.class))).thenAnswer(call -> call.getArgument(0));

        OrderRequestDTO request = OrderRequestDTO.builder()
                .clientIdDTO(7L)
                .recipientNameDTO("Facu Olivieri")
                .productDetailsDTO(List.of(line(1L, 1)))
                .build();

        orderService.createOrder(request);

        verify(orderRepoMock).save(orderCaptor.capture());
        assertSame(client, orderCaptor.getValue().getClient());
    }

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "orderDate", "idOrder");

    @Test
    void nullStateListsAllNewestFirst() {
        Order newer = order(2L);
        Order older = order(1L);
        when(orderRepoMock.findAll(NEWEST_FIRST)).thenReturn(List.of(newer, older));

        List<OrderDTO> result = orderService.findNewestFirst(null);

        assertEquals(List.of(2L, 1L), result.stream().map(OrderDTO::getIdOrderDTO).toList());
        verify(orderRepoMock, never()).findByOrderState(any(), any());
    }

    @Test
    void stateFiltersWithTheSameNewestFirstSort() {
        when(orderRepoMock.findByOrderState(OrderState.confirmation, NEWEST_FIRST))
                .thenReturn(List.of(order(5L), order(3L)));

        List<OrderDTO> result = orderService.findNewestFirst(OrderState.confirmation);

        assertEquals(List.of(5L, 3L), result.stream().map(OrderDTO::getIdOrderDTO).toList());
        verify(orderRepoMock, never()).findAll(any(Sort.class));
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

    private Product product(Long id, String name, Double price) {
        return Product.builder()
                .idProduct(id)
                .prodName(name)
                .prodPrice(price)
                .build();
    }
}
