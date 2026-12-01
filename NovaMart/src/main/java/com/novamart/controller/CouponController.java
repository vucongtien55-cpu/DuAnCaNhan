package com.novamart.controller;

import com.novamart.dto.request.CouponRequest;
import com.novamart.dto.response.ApiResponse;
import com.novamart.entity.Coupon;
import com.novamart.exception.BadRequestException;
import com.novamart.exception.ResourceNotFoundException;
import com.novamart.repository.CouponRepository;
import com.novamart.service.PricingService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

// Admin quản lý mã giảm giá toàn sàn
@RestController
@RequestMapping("/api/v1/admin/coupons")
@PreAuthorize("hasAuthority('ROLE_ADMIN')")
public class CouponController {

    @Autowired
    private CouponRepository couponRepository;

    @GetMapping
    public ResponseEntity<ApiResponse<List<Coupon>>> list() {
        return ResponseEntity.ok(ApiResponse.success(couponRepository.findAll(Sort.by("id").descending())));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<Coupon>> create(@Valid @RequestBody CouponRequest request) {
        String code = PricingService.normalizeCode(request.getCode());
        if (couponRepository.findByCode(code).isPresent()) {
            throw new BadRequestException("Mã giảm giá này đã tồn tại!");
        }
        if ("PERCENT".equals(request.getType()) && request.getValue().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new BadRequestException("Giảm theo phần trăm tối đa là 100");
        }
        Coupon coupon = couponRepository.save(Coupon.builder()
                .code(code)
                .type(request.getType())
                .value(request.getValue())
                .minOrder(request.getMinOrder() == null ? BigDecimal.ZERO : request.getMinOrder())
                .maxDiscount(request.getMaxDiscount())
                .expiresAt(request.getExpiresAt())
                .usageLimit(request.getUsageLimit())
                .active(true)
                .build());
        return ResponseEntity.ok(ApiResponse.success("Đã tạo mã giảm giá", coupon));
    }

    // Bật hoặc ngừng áp dụng một mã
    @PatchMapping("/{id}")
    public ResponseEntity<ApiResponse<Coupon>> setActive(@PathVariable Long id, @RequestParam boolean active) {
        Coupon coupon = couponRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy mã giảm giá"));
        coupon.setActive(active);
        return ResponseEntity.ok(ApiResponse.success("Đã cập nhật mã giảm giá", couponRepository.save(coupon)));
    }
}
