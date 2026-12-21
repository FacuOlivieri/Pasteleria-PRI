package com.pasteleriaPri.Pasteleria.helpers;

import java.math.BigDecimal;
import com.pasteleriaPri.Pasteleria.dto.*;
import com.pasteleriaPri.Pasteleria.entity.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import java.util.stream.Collectors;

public class Mapper {

    public static ClientDTO toClientDTO(Client client) {
        return ClientDTO.builder()
                .idClientDTO(client.getIdClient())
                .usernameDTO(client.getUsername())
                .surnameDTO(client.getSurname())
                .emailDTO(client.getEmail())
                // passwordDTO is input-only: the stored hash never leaves the entity.
                .phoneDTO(client.getPhone())
                .addressDTO(client.getAddress())
                .cityDTO(client.getCity())
                .roleDTO(client.getRole())
                .credentialsVersionDTO(client.getCredentialsVersion())
                .build();
    }

    // idClientDTO, roleDTO and credentialsVersionDTO are mapped entity -> DTO only,
    // never DTO -> entity.
    // For the id, same reasoning as toProduct() below: an id carried back into the
    // entity would make ClientService.save() a silent update of whatever row holds
    // that id, instead of the insert it is supposed to be. For the role the stakes
    // are higher - accepting it from a DTO would turn the public sign-up form into
    // a way to grant yourself the admin panel. ClientService.save() sets it.
    public static Client toClient(ClientDTO clientDTO) {
        return Client.builder()
                .username(clientDTO.getUsernameDTO())
                .surname(clientDTO.getSurnameDTO())
                .email(clientDTO.getEmailDTO())
                .password(clientDTO.getPasswordDTO())
                .phone(clientDTO.getPhoneDTO())
                .address(clientDTO.getAddressDTO())
                .city(clientDTO.getCityDTO())
                .build();
    }

    public static ProductDTO toProductDTO(Product product) {
        return ProductDTO.builder()
                .idProductDTO(product.getIdProduct())
                .prodNameDTO(product.getProdName())
                .prodPriceDTO(product.getProdPrice())
                .prodDescriptionDTO(product.getProdDescription())
                .imagesDTO(product.getImages() != null
                        ? new ArrayList<>(product.getImages())
                        : Collections.emptyList())
                .productTypeDTO(product.getProductType() != null
                        ? toProductTypeDTO(product.getProductType())
                        : null)
                .build();
    }

    // Ids and productType are mapped entity -> DTO only, never DTO -> entity:
    // carrying an id back would turn ProductService.save into an accidental
    // upsert, and toProductType() builds a detached, id-less ProductType that
    // would be inserted as a duplicate category on every save.
    public static Product toProduct(ProductDTO productDTO) {
        return Product.builder()
                .prodName(productDTO.getProdNameDTO())
                .prodPrice(productDTO.getProdPriceDTO())
                .prodDescription(productDTO.getProdDescriptionDTO())
                .images(productDTO.getImagesDTO() != null
                        ? new ArrayList<>(productDTO.getImagesDTO())
                        : new ArrayList<>())
                .build();
    }

    public static PaymentDTO toPaymentDTO(Payment payment) {
        return PaymentDTO.builder()
                .paymentAmountDTO(payment.getPaymentAmount())
                .paymentTypeDTO(payment.getPaymentType())
                .build();
    }

    public static Payment toPayment(PaymentDTO paymentDTO) {
        Payment payment = new Payment();
        payment.setPaymentAmount(paymentDTO.getPaymentAmountDTO());
        payment.setPaymentType(paymentDTO.getPaymentTypeDTO());
        return payment;
    }

    public static ProductBoxDTO toProductBoxDTO(ProductBox productBox) {
        return ProductBoxDTO.builder()
                .totalPriceDTO(productBox.getTotalPrice())
                .boxTypeDTO(productBox.getBoxType())
                .boxSizeDTO(productBox.getBoxSize())
                .productsDTO(productBox.getProducts().stream()
                        .map(Mapper::toProductDTO)
                        .collect(Collectors.toList()))
                .build();
    }

    public static ProductBox toProductBox(ProductBoxDTO productBoxDTO) {
        ProductBox productBox = new ProductBox();
        productBox.setTotalPrice(productBoxDTO.getTotalPriceDTO());
        productBox.setBoxType(productBoxDTO.getBoxTypeDTO());
        productBox.setBoxSize(productBoxDTO.getBoxSizeDTO());
        productBox.setProducts(productBoxDTO.getProductsDTO() != null
                ? productBoxDTO.getProductsDTO().stream().map(Mapper::toProduct).collect(Collectors.toList())
                : Collections.emptyList());
        return productBox;
    }

    public static OrderProductDetailDTO toOrderDetailProductDTO(OrderProductDetail detail) {
        return OrderProductDetailDTO.builder()
                .productIdDTO(detail.getProduct().getIdProduct())
                .productNameDTO(detail.getProduct().getProdName())
                .quantityDTO(detail.getQuantity())
                .unitPriceDTO(detail.getUnitPrice())
                .subtotalDTO(detail.getSubtotal())
                .build();
    }

    public static OrderDTO toOrderDTO(Order order) {
        return OrderDTO.builder()
                .idOrderDTO(order.getIdOrder())
                .couponCodeDTO(order.getCouponCode())
                .subtotalDTO(order.getSubtotalAmount())
                .discountDTO(order.getDiscountAmount())
                .destinationAddressDTO(order.getDestinationAddress())
                .isPaidDTO(order.getIsPaid())
                .orderDateDTO(order.getOrderDate())
                .recipientNameDTO(order.getRecipientName())
                .recipientEmailDTO(order.getRecipientEmail())
                .recipientPhoneDTO(order.getRecipientPhone())
                .orderStateDTO(order.getOrderState())
                .clientDTO(order.getClient() != null ? toClientDTO(order.getClient()) : null)
                .paymentDTO(order.getPayment() != null ? toPaymentDTO(order.getPayment()) : null)
                .orderDetailsDTO(order.getOrderDetails() != null
                        ? order.getOrderDetails().stream().map(Mapper::toOrderDetailProductDTO).collect(Collectors.toList())
                        : Collections.emptyList())
                .productBoxesDTO(order.getProductBoxes() != null
                        ? order.getProductBoxes().stream().map(Mapper::toProductBoxDTO).collect(Collectors.toList())
                        : Collections.emptyList())
                .build();
    }

    // idOrderDTO is mapped entity -> DTO only, never DTO -> entity, same reasoning
    // as toProduct()/toClient(): an id carried back in would turn a save into a
    // silent update of whatever row holds that id.
    public static Order toOrder(OrderDTO orderDTO) {
        Order order = new Order();
        order.setDestinationAddress(orderDTO.getDestinationAddressDTO());
        order.setIsPaid(orderDTO.getIsPaidDTO());
        order.setOrderDate(orderDTO.getOrderDateDTO());
        order.setRecipientName(orderDTO.getRecipientNameDTO());
        order.setRecipientEmail(orderDTO.getRecipientEmailDTO());
        order.setRecipientPhone(orderDTO.getRecipientPhoneDTO());
        order.setOrderState(orderDTO.getOrderStateDTO());
        return order;
    }

    public static ProductTypeDTO toProductTypeDTO(ProductType productType) {
        return ProductTypeDTO.builder()
                .idProductTypeDTO(productType.getIdProductType())
                .productTypeNameDTO(productType.getProductTypeName())
                .build();
    }

    public static ProductType toProductType(ProductTypeDTO productTypeDTO) {
        ProductType productType = new ProductType();
        productType.setProductTypeName(productTypeDTO.getProductTypeNameDTO());
        return productType;
    }

    // The Cart POJO holds a flat product list with no quantity concept, so a
    // round trip through it collapses every cart line to a quantity of 1.
    // CartService keeps the authoritative quantities in session instead.
    public static CartDTO toCartDTO(Cart cart) {
        List<CartItemDTO> items = cart.getProducts().stream()
                .map(product -> CartItemDTO.builder()
                        .productDTO(toProductDTO(product))
                        .quantityDTO(1)
                        .subtotalDTO(Money.lineSubtotal(
                                product.getProdPrice() != null ? product.getProdPrice() : Money.ZERO, 1))
                        .build())
                .collect(Collectors.toList());

        return CartDTO.builder()
                .itemsDTO(items)
                .productBoxesDTO(cart.getProductBoxes().stream()
                        .map(Mapper::toProductBoxDTO)
                        .collect(Collectors.toList()))
                .totalDTO(Money.sum(items.stream().map(CartItemDTO::getSubtotalDTO).toList()))
                .build();
    }

    public static Cart toCart(CartDTO cartDTO) {
        Cart cart = new Cart();
        cart.setProducts(cartDTO.getItemsDTO().stream()
                .map(CartItemDTO::getProductDTO)
                .map(Mapper::toProduct)
                .collect(Collectors.toList()));
        cart.setProductBoxes(cartDTO.getProductBoxesDTO().stream()
                .map(Mapper::toProductBox)
                .collect(Collectors.toList()));
        return cart;
    }

    public static CouponDTO toCouponDTO(Coupon coupon, String statusLabel) {
        return CouponDTO.builder()
                .idDTO(coupon.getIdCoupon())
                .codeDTO(coupon.getCode())
                .discountTypeDTO(coupon.getDiscountType())
                .discountValueDTO(coupon.getDiscountValue())
                .maxDiscountDTO(coupon.getMaxDiscount())
                .usedCountDTO(coupon.getUsedCount())
                .usageLimitDTO(coupon.getUsageLimit())
                .perClientLimitDTO(coupon.getPerClientLimit())
                .expiresOnDTO(coupon.getExpiresOn())
                .activeDTO(coupon.getActive())
                .statusLabelDTO(statusLabel)
                .build();
    }
}
