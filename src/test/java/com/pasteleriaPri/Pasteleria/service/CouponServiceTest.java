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
import com.pasteleriaPri.Pasteleria.repository.CouponClientUsageRepository;
import com.pasteleriaPri.Pasteleria.repository.CouponRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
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

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);
    private static final BigDecimal SUBTOTAL = new BigDecimal("40000.00");

    private static Coupon capped() {
        return new Coupon(7L, "VERANO20", DiscountType.CAPPED_PERCENTAGE, new BigDecimal("20.00"),
                new BigDecimal("5000.00"), 10, null, 0, TODAY, true);
    }

    private Coupon found(Coupon coupon) {
        when(couponRepository.findByCode("VERANO20")).thenReturn(Optional.of(coupon));
        return coupon;
    }

    private static void assertRejected(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String message) {
        assertThatThrownBy(call).isInstanceOf(CouponRejectedException.class).hasMessage(message);
    }

    @Test
    void previewShowsSubtotalDiscountAndTotalWithoutCountingAUse() {
        found(capped());

        CouponPreviewDTO preview = couponService.preview(" verano20 ", 3L, SUBTOTAL, TODAY);

        assertThat(preview.getCodeDTO()).isEqualTo("VERANO20");
        assertThat(preview.getSubtotalDTO()).isEqualByComparingTo("40000.00");
        assertThat(preview.getDiscountDTO()).isEqualByComparingTo("5000.00");
        assertThat(preview.getTotalDTO()).isEqualByComparingTo("35000.00");
        verify(couponRepository, never()).incrementUsage(anyLong(), any());
    }

    @Test
    void redeemRejectsBeforeCounting() {
        assertRejected(() -> couponService.redeem("NADA1", 3L, SUBTOTAL, TODAY), CouponRules.INVALID);
        Coupon coupon = found(capped());
        coupon.setUsedCount(10);
        assertRejected(() -> couponService.redeem("VERANO20", 3L, SUBTOTAL, TODAY), CouponRules.EXHAUSTED);
        assertRejected(() -> couponService.preview("VERANO20", 3L, SUBTOTAL, TODAY), CouponRules.EXHAUSTED);
        verify(couponRepository, never()).incrementUsage(anyLong(), any());
    }

    @Test
    void redeemCountsWithTheDateOfTheOrder() {
        found(capped());
        when(couponRepository.incrementUsage(7L, TODAY)).thenReturn(1);

        CouponPreviewDTO applied = couponService.redeem("VERANO20", 3L, SUBTOTAL, TODAY);

        assertThat(applied.getTotalDTO()).isEqualByComparingTo("35000.00");
        verify(couponRepository).incrementUsage(7L, TODAY);
        verify(couponRepository, never()).save(any());
    }

    /** The database said no: the message comes from the coupon as it is now. */
    private void assertRereadGives(java.util.function.Consumer<Coupon> change, String message) {
        Coupon coupon = found(capped());
        when(couponRepository.incrementUsage(7L, TODAY)).thenReturn(0);
        doAnswer(call -> {
            change.accept(coupon);
            return null;
        }).when(entityManager).refresh(coupon, LockModeType.PESSIMISTIC_READ);

        assertRejected(() -> couponService.redeem("VERANO20", 3L, SUBTOTAL, TODAY), message);
    }

    @Test
    void rereadOfADeactivatedCoupon() {
        assertRereadGives(coupon -> coupon.setActive(false), CouponRules.INVALID);
    }

    @Test
    void rereadOfAnExpiredCoupon() {
        assertRereadGives(coupon -> coupon.setExpiresOn(TODAY.minusDays(1)), CouponRules.EXPIRED);
    }

    @Test
    void rereadOfAnExhaustedCoupon() {
        assertRereadGives(coupon -> coupon.setUsedCount(10), CouponRules.EXHAUSTED);
    }

    @Test
    void rereadWithoutAReasonMeansExhausted() {
        assertRereadGives(coupon -> { }, CouponRules.EXHAUSTED);
    }

    private Coupon perClient(int limit) {
        Coupon coupon = found(capped());
        coupon.setPerClientLimit(limit);
        when(couponRepository.incrementUsage(7L, TODAY)).thenReturn(1);
        return coupon;
    }

    @Test
    void withoutAClientLimitTheUsageTableIsNotWritten() {
        found(capped());
        when(couponRepository.incrementUsage(7L, TODAY)).thenReturn(1);

        couponService.redeem("VERANO20", 3L, SUBTOTAL, TODAY);

        verify(usageRepository, never()).lockUsage(anyLong(), anyLong());
        verify(usageRepository, never()).save(any());
    }

    @Test
    void theFirstUseOfAClientCreatesItsRowAfterCountingTheTotal() {
        Coupon coupon = perClient(2);

        couponService.redeem("VERANO20", 3L, SUBTOTAL, TODAY);

        ArgumentCaptor<CouponClientUsage> usage = ArgumentCaptor.forClass(CouponClientUsage.class);
        InOrder order = inOrder(couponRepository, usageRepository);
        order.verify(couponRepository).incrementUsage(7L, TODAY);
        order.verify(usageRepository).lockUsage(7L, 3L);
        order.verify(usageRepository).save(usage.capture());
        assertThat(usage.getValue().getCoupon()).isSameAs(coupon);
        assertThat(usage.getValue().getClientId()).isEqualTo(3L);
        assertThat(usage.getValue().getUses()).isEqualTo(1);
    }

    @Test
    void anotherUseOfAClientIsAdded() {
        Coupon coupon = perClient(2);
        CouponClientUsage usage = new CouponClientUsage(1L, coupon, 3L, 1);
        when(usageRepository.lockUsage(7L, 3L)).thenReturn(Optional.of(usage));

        couponService.redeem("VERANO20", 3L, SUBTOTAL, TODAY);

        assertThat(usage.getUses()).isEqualTo(2);
    }

    @Test
    void theLockedRowDecidesTheClientLimit() {
        Coupon coupon = perClient(1);
        when(usageRepository.lockUsage(7L, 3L)).thenReturn(Optional.of(new CouponClientUsage(1L, coupon, 3L, 1)));

        assertRejected(() -> couponService.redeem("VERANO20", 3L, SUBTOTAL, TODAY), CouponRules.CLIENT_EXHAUSTED);
    }
}
