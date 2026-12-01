package com.novamart.controller;

import com.novamart.dto.request.ReviewRequest;
import com.novamart.dto.response.ApiResponse;
import com.novamart.service.ReviewService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class ReviewController {

    @Autowired
    private ReviewService reviewService;

    // Public: điểm trung bình và danh sách đánh giá
    @GetMapping("/products/{productId}/reviews")
    public ResponseEntity<ApiResponse<Map<String, Object>>> list(@PathVariable Long productId) {
        return ResponseEntity.ok(ApiResponse.success(reviewService.listForProduct(productId)));
    }

    @PostMapping("/reviews/products/{productId}")
    public ResponseEntity<ApiResponse<Void>> save(Authentication authentication, @PathVariable Long productId,
                                                  @Valid @RequestBody ReviewRequest request) {
        reviewService.save(authentication.getName(), productId, request);
        return ResponseEntity.ok(ApiResponse.success("Đã lưu đánh giá", null));
    }

    @DeleteMapping("/admin/reviews/{id}")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable Long id) {
        reviewService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("Đã xóa đánh giá", null));
    }
}
