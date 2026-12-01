package com.novamart.service;

import com.novamart.entity.Coupon;
import com.novamart.exception.BadRequestException;
import com.novamart.repository.CouponRepository;
import com.novamart.repository.OrderRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * Tính phí vận chuyển và số tiền được giảm. Dùng chung cho báo giá và đặt hàng để hai nơi luôn khớp.
 */
@Service
public class PricingService {

    @Autowired
    private CouponRepository couponRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Value("${app.shipping.fee:30000}")
    private BigDecimal shippingFee;

    @Value("${app.shipping.free-from:500000}")
    private BigDecimal freeShippingFrom;

    // Phí tính cho mỗi kiện (mỗi gian hàng); miễn phí khi tiền hàng của gian đó đạt ngưỡng
    public BigDecimal shippingFeeFor(BigDecimal shopSubtotal) {
        return shopSubtotal.compareTo(freeShippingFrom) >= 0 ? BigDecimal.ZERO : shippingFee;
    }

    public static String normalizeCode(String code) {
        return code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
    }

    /**
     * Số tiền giảm của một mã cho khách này. Mã giảm trên tiền hàng, không giảm phí vận chuyển.
     * lock = true khi đặt hàng để hai đơn đồng thời không cùng dùng lượt cuối.
     */
    public BigDecimal discountFor(String code, Long userId, BigDecimal subtotal, boolean lock) {
        Coupon coupon = (lock ? couponRepository.findByCodeWithLock(code) : couponRepository.findByCode(code))
                .filter(Coupon::isActive)
                .orElseThrow(() -> new BadRequestException("Mã giảm giá không tồn tại hoặc đã ngừng áp dụng!"));
        if (coupon.getExpiresAt() != null && coupon.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BadRequestException("Mã giảm giá đã hết hạn!");
        }
        if (subtotal.compareTo(coupon.getMinOrder()) < 0) {
            throw new BadRequestException("Đơn hàng chưa đạt giá trị tối thiểu để dùng mã này!");
        }
        // Đơn đã hủy không tính là đã dùng mã
        if (orderRepository.existsByCustomerIdAndCouponCodeAndStatusNot(userId, code, "CANCELLED")) {
            throw new BadRequestException("Bạn đã dùng mã giảm giá này rồi!");
        }
        if (coupon.getUsageLimit() != null
                && orderRepository.countByCouponCodeAndStatusNot(code, "CANCELLED") >= coupon.getUsageLimit()) {
            throw new BadRequestException("Mã giảm giá đã hết lượt sử dụng!");
        }

        BigDecimal discount = "PERCENT".equals(coupon.getType())
                ? subtotal.multiply(coupon.getValue()).divide(BigDecimal.valueOf(100), 0, RoundingMode.DOWN)
                : coupon.getValue();
        if (coupon.getMaxDiscount() != null) {
            discount = discount.min(coupon.getMaxDiscount());
        }
        return discount.min(subtotal);
    }
}
