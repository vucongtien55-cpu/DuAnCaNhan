package com.novamart.controller;

import com.novamart.dto.request.CreateProductRequest;
import com.novamart.dto.response.ApiResponse;
import com.novamart.dto.response.ProductResponse;
import com.novamart.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ProductController {

    @Autowired
    private ProductService productService;

    // Public API: Tìm kiếm, lọc, sắp xếp và phân trang sản phẩm đang bán
    // sort: newest (mặc định) | price-asc | price-desc
    @GetMapping("/products")
    public ResponseEntity<ApiResponse<Page<ProductResponse>>> getActiveProducts(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Long shopId,
            @RequestParam(required = false) java.math.BigDecimal minPrice,
            @RequestParam(required = false) java.math.BigDecimal maxPrice,
            @RequestParam(defaultValue = "newest") String sort) {
        // Chỉ nhận các kiểu sắp xếp định sẵn; id làm tiêu chí phụ để phân trang ổn định
        org.springframework.data.domain.Sort order = switch (sort) {
            case "price-asc" -> org.springframework.data.domain.Sort.by("lowestPrice").ascending();
            case "price-desc" -> org.springframework.data.domain.Sort.by("lowestPrice").descending();
            default -> org.springframework.data.domain.Sort.by("createdAt").descending();
        };
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                order.and(org.springframework.data.domain.Sort.by("id").descending()));
        var filter = com.novamart.repository.ProductSpecifications
                .publicSearch(q, categoryId, category, shopId, minPrice, maxPrice);
        return ResponseEntity.ok(ApiResponse.success(productService.getActiveProducts(filter, pageable)));
    }

    // Public API: Xem chi tiết sản phẩm theo ID
    @GetMapping("/products/{id}")
    public ResponseEntity<ApiResponse<ProductResponse>> getProductById(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(productService.getProductById(id)));
    }

    // Seller API: Đăng sản phẩm mới kèm các biến thể và tồn kho ban đầu
    @PostMapping("/seller/products")
    @PreAuthorize("hasAuthority('ROLE_SELLER')")
    public ResponseEntity<ApiResponse<ProductResponse>> createProduct(Authentication authentication,
                                                                      @Valid @RequestBody CreateProductRequest request) {
        ProductResponse product = productService.createProduct(authentication.getName(), request);
        return ResponseEntity.ok(ApiResponse.success("Đăng sản phẩm thành công", product));
    }

    // Seller API: Lấy danh sách sản phẩm của gian hàng mình
    @GetMapping("/seller/products")
    @PreAuthorize("hasAuthority('ROLE_SELLER')")
    public ResponseEntity<ApiResponse<Page<ProductResponse>>> getMyShopProducts(Authentication authentication,
                                                                                @RequestParam(defaultValue = "0") int page,
                                                                                @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return ResponseEntity.ok(ApiResponse.success(productService.getMyShopProducts(authentication.getName(), pageable)));
    }

    // Seller API: Sửa sản phẩm của mình
    @PutMapping("/seller/products/{id}")
    @PreAuthorize("hasAuthority('ROLE_SELLER')")
    public ResponseEntity<ApiResponse<ProductResponse>> updateProduct(Authentication authentication,
                                                                      @PathVariable Long id,
                                                                      @Valid @RequestBody CreateProductRequest request) {
        ProductResponse product = productService.updateProduct(authentication.getName(), id, request);
        return ResponseEntity.ok(ApiResponse.success("Cập nhật sản phẩm thành công", product));
    }

    // Seller API: Xóa sản phẩm của mình
    @DeleteMapping("/seller/products/{id}")
    @PreAuthorize("hasAuthority('ROLE_SELLER')")
    public ResponseEntity<ApiResponse<Void>> deleteProduct(Authentication authentication, @PathVariable Long id) {
        productService.deleteProduct(authentication.getName(), id);
        return ResponseEntity.ok(ApiResponse.success("Đã xóa sản phẩm", null));
    }

    // Seller / Admin API: Cập nhật trạng thái sản phẩm (DRAFT, ACTIVE, INACTIVE)
    @PatchMapping("/seller/products/{id}/status")
    @PreAuthorize("hasAnyAuthority('ROLE_SELLER', 'ROLE_ADMIN')")
    public ResponseEntity<ApiResponse<ProductResponse>> updateProductStatus(Authentication authentication,
                                                                            @PathVariable Long id,
                                                                            @RequestParam String status,
                                                                            @RequestParam(required = false) String note) {
        ProductResponse product = productService.updateProductStatus(authentication.getName(), id, status, note);
        return ResponseEntity.ok(ApiResponse.success("Cập nhật trạng thái sản phẩm thành công", product));
    }
}