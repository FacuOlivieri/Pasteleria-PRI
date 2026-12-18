package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.CouponDTO;
import com.pasteleriaPri.Pasteleria.dto.CouponFormDTO;

import java.util.List;

public interface ICouponService {

    void create(CouponFormDTO form);

    List<CouponDTO> findAll();

    void activate(Long id);

    void deactivate(Long id);
}
