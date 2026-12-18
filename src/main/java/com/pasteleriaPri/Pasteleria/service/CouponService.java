package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.CouponDTO;
import com.pasteleriaPri.Pasteleria.dto.CouponFormDTO;
import com.pasteleriaPri.Pasteleria.entity.Coupon;
import com.pasteleriaPri.Pasteleria.entity.DiscountType;
import com.pasteleriaPri.Pasteleria.exception.InvalidCouponDataException;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import com.pasteleriaPri.Pasteleria.helpers.CouponRules;
import com.pasteleriaPri.Pasteleria.helpers.Mapper;
import com.pasteleriaPri.Pasteleria.helpers.Money;
import com.pasteleriaPri.Pasteleria.helpers.Validator;
import com.pasteleriaPri.Pasteleria.repository.CouponRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@Transactional
public class CouponService implements ICouponService {

    @Autowired
    private CouponRepository couponRepository;

    @Override
    public void create(CouponFormDTO form) {
        String code = CouponRules.normalizeCode(form.getCodeDTO());
        boolean taken = CouponRules.hasValidCodeFormat(code) && couponRepository.existsByCode(code);
        List<String> errors = CouponRules.validateCreation(form, taken, LocalDate.now());
        if (!errors.isEmpty()) {
            throw new InvalidCouponDataException(errors);
        }
        DiscountType type = CouponRules.parseType(form.getTypeDTO());
        Coupon coupon = new Coupon(null, code, type,
                Money.normalize(CouponRules.parseDecimal(form.getValueDTO())),
                type == DiscountType.CAPPED_PERCENTAGE
                        ? Money.normalize(CouponRules.parseDecimal(form.getCapDTO())) : null,
                CouponRules.parsePositiveInt(form.getUsageLimitDTO()),
                CouponRules.parsePositiveInt(form.getPerClientLimitDTO()),
                0,
                Validator.isBlank(form.getExpiresOnDTO()) ? null : CouponRules.parseDate(form.getExpiresOnDTO()),
                true);
        try {
            couponRepository.saveAndFlush(coupon);
        } catch (DataIntegrityViolationException e) {
            // Two identical forms at once: the unique column decides.
            throw new InvalidCouponDataException(List.of(CouponRules.CODE_TAKEN));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<CouponDTO> findAll() {
        LocalDate today = LocalDate.now();
        return couponRepository.findAll(Sort.by(Sort.Direction.DESC, "idCoupon")).stream()
                .map(coupon -> Mapper.toCouponDTO(coupon, CouponRules.statusLabel(coupon, today)))
                .toList();
    }

    @Override
    public void activate(Long id) {
        setActive(id, true);
    }

    @Override
    public void deactivate(Long id) {
        setActive(id, false);
    }

    private void setActive(Long id, boolean active) {
        Coupon coupon = couponRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Coupon not found"));
        coupon.setActive(active);
        couponRepository.save(coupon);
    }
}
