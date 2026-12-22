package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.CartDTO;
import com.pasteleriaPri.Pasteleria.dto.CartItemDTO;
import com.pasteleriaPri.Pasteleria.dto.CheckoutFormDTO;
import com.pasteleriaPri.Pasteleria.dto.ClientDTO;
import com.pasteleriaPri.Pasteleria.dto.CouponPreviewDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderLineRequestDTO;
import com.pasteleriaPri.Pasteleria.dto.OrderRequestDTO;
import com.pasteleriaPri.Pasteleria.exception.CouponRejectedException;
import com.pasteleriaPri.Pasteleria.exception.InvalidOrderDataException;
import com.pasteleriaPri.Pasteleria.helpers.CouponRules;
import com.pasteleriaPri.Pasteleria.helpers.HourlyCap;
import jakarta.mail.MessagingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Sits between the cart and the order: it is the only place that knows how a
 * typed-in address becomes the single destinationAddress string an Order
 * stores, and that a successful order empties the cart.
 */
@Service
public class CheckoutService implements ICheckoutService {

    private static final Logger log = LoggerFactory.getLogger(CheckoutService.class);

    @Autowired
    private ICartService cartService;

    @Autowired
    private IOrderService orderService;

    @Autowired
    private IEmailService emailService;

    @Autowired
    private ICouponService couponService;

    private HourlyCap orderEmailCap;

    // One slot per order, covering both of its emails.
    @Value("${app.checkout.max-order-emails-per-hour}")
    void setMaxOrderEmailsPerHour(int maxOrderEmailsPerHour) {
        orderEmailCap = new HourlyCap(maxOrderEmailsPerHour);
    }

    @Override
    public CheckoutFormDTO prefillForm(ClientDTO client) {
        if (client == null) {
            return new CheckoutFormDTO();
        }

        // The account address is one free-text field, so it seeds the street and
        // the rest is left for the buyer. Prefilling is a courtesy, not a lock:
        // every field stays editable so a gift can go somewhere else entirely.
        return CheckoutFormDTO.builder()
                .recipientNameDTO(fullName(client))
                .recipientEmailDTO(client.getEmailDTO())
                .recipientPhoneDTO(client.getPhoneDTO())
                .streetDTO(client.getAddressDTO())
                .cityDTO(client.getCityDTO())
                .build();
    }

    @Override
    public CouponPreviewDTO previewCoupon(String code, ClientDTO client) {
        if (client == null) {
            throw new CouponRejectedException(CouponRules.GUEST);
        }
        return couponService.preview(code, client.getIdClientDTO(), cartService.getCart().getTotalDTO(),
                LocalDate.now());
    }

    @Override
    public OrderDTO placeOrder(CheckoutFormDTO form, ClientDTO client) {
        CartDTO cart = cartService.getCart();

        if (cart.getItemsDTO() == null || cart.getItemsDTO().isEmpty()) {
            throw new IllegalStateException("Cannot place an order with an empty cart");
        }

        String coupon = isBlank(form.getAppliedCouponDTO()) ? null : form.getAppliedCouponDTO();
        if (client == null && (coupon != null || !isBlank(form.getCouponDTO()))) {
            throw new CouponRejectedException(CouponRules.GUEST);
        }

        // Checked here, not in OrderService: once joined, a postal code alone looks like an address.
        requireFilled(form.getStreetDTO(), "La dirección es obligatoria.");
        requireFilled(form.getPostalCodeDTO(), "El código postal es obligatorio.");
        requireFilled(form.getCityDTO(), "La ciudad es obligatoria.");

        // OrderLineRequestDTO cannot carry a price even by accident, which is the
        // point: OrderService reads every price from the product rows. Trusting a
        // price that travelled through the browser is how a cart ends up billing
        // whatever the buyer decided it should.
        List<OrderLineRequestDTO> details = new ArrayList<>();
        for (CartItemDTO item : cart.getItemsDTO()) {
            details.add(OrderLineRequestDTO.builder()
                    .productIdDTO(item.getProductDTO().getIdProductDTO())
                    .quantityDTO(item.getQuantityDTO())
                    .build());
        }

        OrderRequestDTO request = OrderRequestDTO.builder()
                .clientIdDTO(client != null ? client.getIdClientDTO() : null)
                .destinationAddressDTO(composeAddress(form))
                .recipientNameDTO(form.getRecipientNameDTO())
                .recipientEmailDTO(form.getRecipientEmailDTO())
                .recipientPhoneDTO(form.getRecipientPhoneDTO())
                .productDetailsDTO(details)
                .build();

        OrderDTO order = coupon == null
                ? orderService.createOrder(request)
                : orderService.createOrder(request, coupon);

        // Only after the order is safely saved. An exception above leaves the
        // cart untouched so the buyer can retry without rebuilding it.
        cartService.clear();

        sendOrderEmails(order);

        return order;
    }

    /**
     * The order is already saved and the cart already cleared by the time this
     * runs, so nothing here is allowed to undo that. A broken mail server is not
     * a reason to tell a customer their order failed when it did not - the
     * failure only gets logged, never thrown back at the caller.
     */
    private void sendOrderEmails(OrderDTO order) {
        // Anyone can order with someone else's email: over the limit the order stays, the emails don't go.
        if (!orderEmailCap.tryAcquire(Instant.now())) {
            log.warn("Hourly order email limit reached: no confirmation sent for order {}", order.getIdOrderDTO());
            return;
        }
        try {
            emailService.sendOrderConfirmationToShop(order);
            emailService.sendOrderConfirmationToClient(order);
        } catch (MessagingException | RuntimeException e) {
            log.error("Failed to send order confirmation email(s) for order {}", order.getIdOrderDTO(), e);
        }
    }

    /////////////////////////////////////// Métodos HELPERS  ///////////////////////////////////////

    /**
     * Order stores the destination as one string, so the typed fields are joined
     * here rather than in the controller or the template - a template is not the
     * place to decide what an address looks like.
     */
    private String composeAddress(CheckoutFormDTO form) {
        List<String> parts = new ArrayList<>();

        addIfPresent(parts, form.getStreetDTO());
        addIfPresent(parts, prefixed("Depto ", form.getApartmentDTO()));
        addIfPresent(parts, prefixed("CP ", form.getPostalCodeDTO()));
        addIfPresent(parts, form.getCityDTO());

        return String.join(", ", parts);
    }

    private void requireFilled(String value, String message) {
        if (isBlank(value)) {
            throw new InvalidOrderDataException(message);
        }
    }

    private String fullName(ClientDTO client) {
        List<String> parts = new ArrayList<>();
        addIfPresent(parts, client.getUsernameDTO());
        addIfPresent(parts, client.getSurnameDTO());
        return String.join(" ", parts);
    }

    private String prefixed(String prefix, String value) {
        return isBlank(value) ? null : prefix + value.trim();
    }

    private void addIfPresent(List<String> parts, String value) {
        if (!isBlank(value)) {
            parts.add(value.trim());
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
