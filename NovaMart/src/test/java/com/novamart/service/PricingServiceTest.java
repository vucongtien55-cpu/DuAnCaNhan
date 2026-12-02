package com.novamart.service;

import com.novamart.entity.Coupon;
import com.novamart.exception.BadRequestException;
import com.novamart.repository.CouponRepository;
import com.novamart.repository.OrderRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PricingServiceTest {

    @Mock private CouponRepository couponRepository;
    @Mock private OrderRepository orderRepository;
    @InjectMocks private PricingService service;

    private static BigDecimal money(long value) {
        return BigDecimal.valueOf(value);
    }

    private Coupon coupon(String type, long value) {
        Coupon coupon = Coupon.builder().code("MA").type(type).value(money(value))
                .minOrder(money(100_000)).active(true).build();
        when(couponRepository.findByCode("MA")).thenReturn(Optional.of(coupon));
        return coupon;
    }

    @Test
    void shippingIsFreeFromTheThreshold() {
        ReflectionTestUtils.setField(service, "shippingFee", money(30_000));
        ReflectionTestUtils.setField(service, "freeShippingFrom", money(500_000));

        assertEquals(money(30_000), service.shippingFeeFor(money(499_999)));
        assertEquals(BigDecimal.ZERO, service.shippingFeeFor(money(500_000)));
    }

    @Test
    void percentDiscountIsRoundedDownAndCapped() {
        Coupon coupon = coupon("PERCENT", 10);
        assertEquals(money(12_345), service.discountFor("MA", 1L, money(123_456), false));

        coupon.setMaxDiscount(money(5_000));
        assertEquals(money(5_000), service.discountFor("MA", 1L, money(123_456), false));
    }

    @Test
    void amountDiscountNeverExceedsTheSubtotal() {
        coupon("AMOUNT", 999_999);

        assertEquals(money(150_000), service.discountFor("MA", 1L, money(150_000), false));
    }

    @Test
    void expiredBelowMinimumOrReusedCouponsAreRefused() {
        Coupon coupon = coupon("AMOUNT", 10_000);
        assertThrows(BadRequestException.class, () -> service.discountFor("MA", 1L, money(99_999), false));

        coupon.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        assertThrows(BadRequestException.class, () -> service.discountFor("MA", 1L, money(200_000), false));

        coupon.setExpiresAt(null);
        when(orderRepository.existsByCustomerIdAndCouponCodeAndStatusNot(1L, "MA", "CANCELLED")).thenReturn(true);
        assertThrows(BadRequestException.class, () -> service.discountFor("MA", 1L, money(200_000), false));
    }
}
