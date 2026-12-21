package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.CouponDTO;
import com.pasteleriaPri.Pasteleria.dto.CouponFormDTO;
import com.pasteleriaPri.Pasteleria.dto.CouponPreviewDTO;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface ICouponService {

    void create(CouponFormDTO form);

    List<CouponDTO> findAll();

    void activate(Long id);

    void deactivate(Long id);

    /** What the order would cost with this coupon. Counts no use. */
    CouponPreviewDTO preview(String code, Long clientId, BigDecimal subtotal, LocalDate today);

    /** Counts one use. Call it inside the transaction that saves the order. */
    CouponPreviewDTO redeem(String code, Long clientId, BigDecimal subtotal, LocalDate today);
}
