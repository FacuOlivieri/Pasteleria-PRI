package com.pasteleriaPri.Pasteleria.service;

import com.pasteleriaPri.Pasteleria.dto.CouponDTO;
import com.pasteleriaPri.Pasteleria.dto.CouponFormDTO;
import com.pasteleriaPri.Pasteleria.entity.Coupon;
import com.pasteleriaPri.Pasteleria.entity.DiscountType;
import com.pasteleriaPri.Pasteleria.exception.InvalidCouponDataException;
import com.pasteleriaPri.Pasteleria.exception.NotFoundException;
import com.pasteleriaPri.Pasteleria.helpers.CouponRules;
import com.pasteleriaPri.Pasteleria.repository.CouponClientUsageRepository;
import com.pasteleriaPri.Pasteleria.repository.CouponRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CouponServiceTest {

    @Mock
    private CouponRepository couponRepository;
    @Mock
    private CouponClientUsageRepository usageRepository;
    @Mock
    private EntityManager entityManager;

    @InjectMocks
    private CouponService couponService;

    @Captor
    private ArgumentCaptor<Coupon> saved;

    private static CouponFormDTO.CouponFormDTOBuilder form() {
        return CouponFormDTO.builder().codeDTO(" verano20 ").typeDTO("CAPPED_PERCENTAGE").valueDTO("12.500")
                .capDTO("10.500").usageLimitDTO("10");
    }

    private static Coupon coupon(Long id, boolean active, LocalDate expiresOn) {
        return new Coupon(id, "C" + id, DiscountType.FIXED_AMOUNT, new BigDecimal("10.00"), null, 5, null, 0,
                expiresOn, active);
    }

    private static List<String> messagesOf(Throwable e) {
        return ((InvalidCouponDataException) e).getMessages();
    }

    @Test
    void createSavesAnActiveCouponWithExactAmounts() {
        couponService.create(form().build());

        verify(couponRepository).saveAndFlush(saved.capture());
        Coupon coupon = saved.getValue();
        assertThat(coupon.getCode()).isEqualTo("VERANO20");
        assertThat(coupon.getDiscountType()).isEqualTo(DiscountType.CAPPED_PERCENTAGE);
        assertThat(coupon.getDiscountValue()).isEqualTo(new BigDecimal("12.50"));
        assertThat(coupon.getMaxDiscount()).isEqualTo(new BigDecimal("10.50"));
        assertThat(coupon.getUsageLimit()).isEqualTo(10);
        assertThat(coupon.getPerClientLimit()).isNull();
        assertThat(coupon.getExpiresOn()).isNull();
        assertThat(coupon.getUsedCount()).isZero();
        assertThat(coupon.getActive()).isTrue();
    }

    @Test
    void createIgnoresTheCapOfOtherTypes() {
        couponService.create(form().typeDTO("FIXED_AMOUNT").valueDTO("10.500").perClientLimitDTO("2").build());

        verify(couponRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getDiscountValue()).isEqualTo(new BigDecimal("10.50"));
        assertThat(saved.getValue().getMaxDiscount()).isNull();
        assertThat(saved.getValue().getPerClientLimit()).isEqualTo(2);
    }

    @Test
    void createDoesNotSaveAnInvalidAmount() {
        assertThatThrownBy(() -> couponService.create(form().typeDTO("FIXED_AMOUNT").valueDTO("1.234").build()))
                .satisfies(e -> assertThat(messagesOf(e)).containsExactly(CouponRules.AMOUNT_DECIMALS));

        verify(couponRepository, never()).saveAndFlush(any());
    }

    @Test
    void createDoesNotQueryTheCodeWhenItsFormatIsInvalid() {
        assertThatThrownBy(() -> couponService.create(form().codeDTO("a").build()))
                .isInstanceOf(InvalidCouponDataException.class);

        verify(couponRepository, never()).existsByCode(any());
    }

    @Test
    void createRejectsATakenCode() {
        when(couponRepository.existsByCode("VERANO20")).thenReturn(true);

        assertThatThrownBy(() -> couponService.create(form().build()))
                .satisfies(e -> assertThat(messagesOf(e)).containsExactly(CouponRules.CODE_TAKEN));
    }

    @Test
    void createReportsATakenCodeWhenTheDatabaseRejectsIt() {
        when(couponRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("unique"));

        assertThatThrownBy(() -> couponService.create(form().build()))
                .satisfies(e -> assertThat(messagesOf(e)).containsExactly(CouponRules.CODE_TAKEN));
    }

    @Test
    void findAllListsNewestFirstWithItsLabel() {
        when(couponRepository.findAll(Sort.by(Sort.Direction.DESC, "idCoupon"))).thenReturn(
                List.of(coupon(2L, true, LocalDate.now().minusDays(1)), coupon(1L, false, null)));

        assertThat(couponService.findAll()).extracting(CouponDTO::getCodeDTO, CouponDTO::getStatusLabelDTO)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("C2", "Vencido"),
                        org.assertj.core.groups.Tuple.tuple("C1", "Desactivado"));
    }

    @Test
    void activateAndDeactivateFlipTheSwitch() {
        Coupon coupon = coupon(1L, true, null);
        when(couponRepository.findById(1L)).thenReturn(Optional.of(coupon));

        couponService.deactivate(1L);
        assertThat(coupon.getActive()).isFalse();

        couponService.activate(1L);
        assertThat(coupon.getActive()).isTrue();
    }

    @Test
    void activatingAMissingCouponIsNotFound() {
        assertThatThrownBy(() -> couponService.activate(9L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void offersNoWayToEditOrDelete() {
        assertThat(Arrays.stream(ICouponService.class.getMethods()).map(java.lang.reflect.Method::getName))
                .noneMatch(name -> name.startsWith("update") || name.startsWith("delete"));
    }
}
