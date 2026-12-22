package com.pasteleriaPri.Pasteleria.service;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.dto.CouponPreviewDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderLineRequestDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderPageDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderRequestDTO;
import com.pasteleriaPri.Pasteleria.entity.*;
import com.pasteleriaPri.Pasteleria.exception.CouponRejectedException;
import com.pasteleriaPri.Pasteleria.exception.InvalidOrderDataException;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import com.pasteleriaPri.Pasteleria.helpers.CouponRules;
import com.pasteleriaPri.Pasteleria.helpers.Mapper;
import com.pasteleriaPri.Pasteleria.helpers.Money;
import com.pasteleriaPri.Pasteleria.helpers.Validator;
import com.pasteleriaPri.Pasteleria.repository.ClientRepository;
import com.pasteleriaPri.Pasteleria.repository.OrderRepository;
import com.pasteleriaPri.Pasteleria.repository.ProductRepository;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@Transactional
public class OrderService implements IOrderService {

    // idOrder breaks ties between orders placed the same day (orderDate has no time part).
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "orderDate", "idOrder");

    static final int PAGE_SIZE = 20;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ICouponService couponService;

    @Override
    public OrderDTO createOrder(OrderRequestDTO orderRequestDTO) {
        return createOrder(orderRequestDTO, null);
    }

    @Override
    public OrderDTO createOrder(OrderRequestDTO orderRequestDTO, String couponCode) {
        // Order of checks (RF-29): missing client, then missing products (both 404), and only
        // then the lines and the delivery data (400). Done here rather than in a controller:
        // OrderRestController and the web checkout both land on this method, and a rule
        // that only one of the two doors enforces is not a rule.
        // Guest checkout: no client id means no account behind the order. The
        // recipient name/email/phone carried on the order itself are what keeps
        // it reachable, so a null client here is a valid state, not a failure.
        Client client = orderRequestDTO.getClientIdDTO() != null
                ? clientRepository.findById(orderRequestDTO.getClientIdDTO())
                        .orElseThrow(() -> new NotFoundException("Client not found"))
                : null;

        List<OrderLineRequestDTO> lines = orderRequestDTO.getProductDetailsDTO();
        List<Product> products = findProducts(lines);
        validateLines(lines);
        Validator.orderDataError(orderRequestDTO).ifPresent(message -> {
            throw new InvalidOrderDataException(message);
        });

        List<OrderProductDetail> orderDetails = new ArrayList<>();
        Order order = createNewOrder(orderRequestDTO, client);

        //Por cada producto que este en la request del Cliente, se crea la linea en la orden de la compra
        for (int i = 0; i < lines.size(); i++) {
            OrderLineRequestDTO productDetailDTO = lines.get(i);
            Product product = products.get(i);

            //Calculo Subtotal del Producto. El precio sale SIEMPRE de la fila del
            //producto: lo unico que aporta la request es que producto y cuantos.
            BigDecimal unitPrice = product.getProdPrice();
            BigDecimal subtotal = Money.lineSubtotal(unitPrice, productDetailDTO.getQuantityDTO());

            //Creacion de la linea del Producto
            OrderProductDetail detail = OrderProductDetail.builder()
                    .product(product)
                    .quantity(productDetailDTO.getQuantityDTO())
                    .unitPrice(unitPrice)
                    .subtotal(subtotal)
                    .order(order)
                    .build();

            orderDetails.add(detail);
        }

        Payment payment = new Payment();
        payment.setPaymentAmount(Money.sum(orderDetails.stream().map(OrderProductDetail::getSubtotal).toList()));
        if (couponCode != null) {
            applyCoupon(couponCode, order, payment);
        }

        order.setOrderDetails(orderDetails);
        order.setPayment(payment);

        return Mapper.toOrderDTO(orderRepository.save(order));
    }



    @Override
    public Optional<OrderDTO> findById(Long id) {
        return Optional.of(orderRepository.findById(id)
                .map(Mapper::toOrderDTO)
                .orElseThrow(() -> new NotFoundException("Order not found")));
    }

    @Override
    public OrderPageDTO findNewestFirst(OrderState state, int page) {
        if (page < 1) {
            throw new InvalidOrderDataException("El número de página debe ser al menos 1.");
        }
        // The query takes the offset as an int: a huge page number would overflow it.
        int cappedPage = Math.min(page, Integer.MAX_VALUE / PAGE_SIZE);
        Pageable pageable = PageRequest.of(cappedPage - 1, PAGE_SIZE, NEWEST_FIRST);
        Page<Order> orders = state == null
                ? orderRepository.findAll(pageable)
                : orderRepository.findByOrderState(state, pageable);
        return OrderPageDTO.builder()
                .orders(orders.stream().map(Mapper::toOrderDTO).toList())
                .page(page)
                .totalPages(orders.getTotalPages())
                .totalOrders(orders.getTotalElements())
                .build();
    }

    @Override
    public long count() {
        return orderRepository.count();
    }

    @Override
    public void deleteById(Long id) {
        orderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Order not found"));
        orderRepository.deleteById(id);
    }

    @Override
    public List<OrderDTO> findByClientId(Long clientId) {
        if (!clientRepository.existsById(clientId)) {
            throw new NotFoundException("Client not found");
        }
        List<Order> orders = orderRepository.findByClientIdClient(clientId);
        List<OrderDTO> orderDTOs = new ArrayList<>();
        for (Order order : orders) {
            orderDTOs.add(Mapper.toOrderDTO(order));
        }
        return orderDTOs;
    }

    @Override
    public OrderDTO updateOrderState(Long id, OrderState orderState) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Order not found"));
        order.setOrderState(orderState);
        return Mapper.toOrderDTO(orderRepository.save(order));
    }



    /////////////////////////////////////// Métodos HELPERS  ///////////////////////////////////////

    /** Counts the use in this same transaction: if the order is not saved, neither is the use. */
    private void applyCoupon(String couponCode, Order order, Payment payment) {
        if (order.getClient() == null) {
            throw new CouponRejectedException(CouponRules.GUEST);
        }
        CouponPreviewDTO applied = couponService.redeem(couponCode, order.getClient().getIdClient(),
                payment.getPaymentAmount(), order.getOrderDate());
        order.setCouponCode(applied.getCodeDTO());
        order.setSubtotalAmount(applied.getSubtotalDTO());
        order.setDiscountAmount(applied.getDiscountDTO());
        payment.setPaymentAmount(applied.getTotalDTO());
    }

    /**
     * The quantity is the one number from the request that this service uses
     * as-is, and it multiplies the price - so it is the one number worth
     * guarding. A negative quantity would produce a negative subtotal and pull
     * the order total down; a null one would blow up unboxing in the loop.
     */
    private void validateLines(List<OrderLineRequestDTO> lines) {
        if (lines == null || lines.isEmpty()) {
            throw new InvalidOrderDataException("El pedido necesita al menos un producto.");
        }

        Map<Long, Integer> unitsByProduct = new HashMap<>();
        for (OrderLineRequestDTO line : lines) {
            if (line == null || line.getProductIdDTO() == null) {
                throw new InvalidOrderDataException("Cada línea del pedido necesita un producto.");
            }
            if (line.getQuantityDTO() == null || line.getQuantityDTO() < 1) {
                throw new InvalidOrderDataException("La cantidad de cada producto debe ser al menos 1.");
            }
            // Added up per product; each line is capped first so the sum cannot overflow.
            int units = unitsByProduct.merge(line.getProductIdDTO(),
                    Math.min(line.getQuantityDTO(), Validator.MAX_QUANTITY_PER_PRODUCT + 1), Integer::sum);
            if (units > Validator.MAX_QUANTITY_PER_PRODUCT) {
                throw new InvalidOrderDataException("No se pueden pedir más de "
                        + Validator.MAX_QUANTITY_PER_PRODUCT + " unidades de un mismo producto.");
            }
        }
    }

    /**
     * Resolves every line that carries a product id, in line order; null where a line has no id
     * (validateLines rejects those right after). A missing product is a 404 here, before any 400.
     */
    private List<Product> findProducts(List<OrderLineRequestDTO> lines) {
        List<Product> products = new ArrayList<>();
        if (lines == null) {
            return products;
        }
        for (OrderLineRequestDTO line : lines) {
            Long productId = line == null ? null : line.getProductIdDTO();
            products.add(productId == null ? null : productRepository.findById(productId)
                    .orElseThrow(() -> new NotFoundException("Product not found with id: " + productId)));
        }
        return products;
    }

    private @NonNull Order createNewOrder(OrderRequestDTO orderRequestDTO, Client client) {
        Order order = new Order();
        order.setDestinationAddress(orderRequestDTO.getDestinationAddressDTO());
        order.setRecipientName(orderRequestDTO.getRecipientNameDTO());
        order.setRecipientEmail(orderRequestDTO.getRecipientEmailDTO());
        order.setRecipientPhone(orderRequestDTO.getRecipientPhoneDTO());
        order.setIsPaid(false);
        order.setOrderDate(LocalDate.now());
        order.setOrderState(OrderState.confirmation);
        order.setClient(client);
        order.setProductBoxes(new ArrayList<>());
        return order;
    }


}
