package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.CouponDTO;
import com.pasteleriaPri.Pasteleria.dto.CouponFormDTO;
import com.pasteleriaPri.Pasteleria.dto.CouponPreviewDTO;
import com.pasteleriaPri.Pasteleria.entity.Coupon;
import com.pasteleriaPri.Pasteleria.entity.CouponClientUsage;
import com.pasteleriaPri.Pasteleria.entity.DiscountType;
import com.pasteleriaPri.Pasteleria.exception.CouponRejectedException;
import com.pasteleriaPri.Pasteleria.exception.InvalidCouponDataException;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import com.pasteleriaPri.Pasteleria.helpers.CouponRules;
import com.pasteleriaPri.Pasteleria.helpers.Mapper;
import com.pasteleriaPri.Pasteleria.helpers.Money;
import com.pasteleriaPri.Pasteleria.helpers.Validator;
import com.pasteleriaPri.Pasteleria.repository.CouponClientUsageRepository;
import com.pasteleriaPri.Pasteleria.repository.CouponRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
@Transactional
public class CouponService implements ICouponService {

    @Autowired
    private CouponRepository couponRepository;

    @Autowired
    private CouponClientUsageRepository usageRepository;

    @PersistenceContext
    private EntityManager entityManager;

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

    @Override
    @Transactional(readOnly = true)
    public CouponPreviewDTO preview(String code, Long clientId, BigDecimal subtotal, LocalDate today) {
        Coupon coupon = findByCode(code);
        reject(coupon, usesOf(coupon, clientId), subtotal, today);
        return priced(coupon, subtotal);
    }

    @Override
    public CouponPreviewDTO redeem(String code, Long clientId, BigDecimal subtotal, LocalDate today) {
        Coupon coupon = findByCode(code);
        int uses = usesOf(coupon, clientId);
        reject(coupon, uses, subtotal, today);

        // From here on the database decides: the read above may be stale. Never save(coupon) here.
        if (couponRepository.incrementUsage(coupon.getIdCoupon(), today) == 0) {
            // refresh, not findById: it reads the last committed row instead of the loaded object.
            entityManager.refresh(coupon, LockModeType.PESSIMISTIC_READ);
            throw new CouponRejectedException(CouponRules.rejection(coupon, uses, subtotal, today)
                    .orElse(CouponRules.EXHAUSTED));
        }
        if (coupon.getPerClientLimit() != null) {
            countClientUse(coupon, clientId);
        }
        return priced(coupon, subtotal);
    }

    // Always after incrementUsage: that UPDATE holds the coupon row, so only one order gets here at a time.
    private void countClientUse(Coupon coupon, Long clientId) {
        CouponClientUsage usage = usageRepository.lockUsage(coupon.getIdCoupon(), clientId).orElse(null);
        if (usage == null) {
            usageRepository.save(new CouponClientUsage(null, coupon, clientId, 1));
            return;
        }
        // The row was already loaded by usesOf, so the locked query returns that stale object: reread it.
        entityManager.refresh(usage, LockModeType.PESSIMISTIC_WRITE);
        if (usage.getUses() >= coupon.getPerClientLimit()) {
            throw new CouponRejectedException(CouponRules.CLIENT_EXHAUSTED);
        } else {
            usage.setUses(usage.getUses() + 1);
        }
    }

    private Coupon findByCode(String code) {
        return couponRepository.findByCode(CouponRules.normalizeCode(code)).orElse(null);
    }

    private int usesOf(Coupon coupon, Long clientId) {
        if (coupon == null) {
            return 0;
        }
        return usageRepository.findByCouponIdCouponAndClientId(coupon.getIdCoupon(), clientId)
                .map(CouponClientUsage::getUses)
                .orElse(0);
    }

    private void reject(Coupon coupon, int uses, BigDecimal subtotal, LocalDate today) {
        CouponRules.rejection(coupon, uses, subtotal, today).ifPresent(message -> {
            throw new CouponRejectedException(message);
        });
    }

    private CouponPreviewDTO priced(Coupon coupon, BigDecimal subtotal) {
        BigDecimal discount = CouponRules.discount(coupon.getDiscountType(), coupon.getDiscountValue(),
                coupon.getMaxDiscount(), subtotal);
        return CouponPreviewDTO.builder()
                .codeDTO(coupon.getCode())
                .subtotalDTO(subtotal)
                .discountDTO(discount)
                .totalDTO(subtotal.subtract(discount))
                .build();
    }

    private void setActive(Long id, boolean active) {
        Coupon coupon = couponRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Coupon not found"));
        coupon.setActive(active);
        couponRepository.save(coupon);
    }
}
