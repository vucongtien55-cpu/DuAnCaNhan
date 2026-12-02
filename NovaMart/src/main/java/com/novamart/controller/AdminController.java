package com.novamart.controller;

import com.novamart.dto.response.*;
import com.novamart.service.OrderService;
import com.novamart.service.PaymentService;
import com.novamart.service.ProductService;
import com.novamart.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

// Quản trị toàn sàn: người dùng, đơn hàng, sản phẩm
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasAuthority('ROLE_ADMIN')")
public class AdminController {

    @Autowired
    private UserService userService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private ProductService productService;

    private Pageable newestFirst(int page, int size, String property) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by(property).descending());
    }

    @GetMapping("/users")
    public ResponseEntity<ApiResponse<Page<UserResponse>>> getUsers(@RequestParam(required = false) String q,
                                                                    @RequestParam(defaultValue = "0") int page,
                                                                    @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(userService.searchUsers(q, newestFirst(page, size, "id"))));
    }

    // Khóa hoặc mở khóa tài khoản
    @PatchMapping("/users/{id}/lock")
    public ResponseEntity<ApiResponse<UserResponse>> setLocked(Authentication authentication,
                                                               @PathVariable Long id,
                                                               @RequestParam boolean locked) {
        UserResponse user = userService.setLocked(authentication.getName(), id, locked);
        return ResponseEntity.ok(ApiResponse.success(locked ? "Đã khóa tài khoản" : "Đã mở khóa tài khoản", user));
    }

    @GetMapping("/orders")
    public ResponseEntity<ApiResponse<Page<OrderResponse>>> getOrders(@RequestParam(required = false) String status,
                                                                      @RequestParam(defaultValue = "0") int page,
                                                                      @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(orderService.getAllOrders(status, newestFirst(page, size, "id"))));
    }

    // Ghi nhận đã hoàn tiền cho khách (hoàn tiền thực hiện ngoài hệ thống)
    @PatchMapping("/orders/{id}/refunded")
    public ResponseEntity<ApiResponse<PaymentResponse>> markRefunded(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success("Đã ghi nhận hoàn tiền", paymentService.markRefunded(id)));
    }

    @GetMapping("/products")
    public ResponseEntity<ApiResponse<Page<ProductResponse>>> getProducts(@RequestParam(required = false) String q,
                                                                          @RequestParam(required = false) String status,
                                                                          @RequestParam(defaultValue = "0") int page,
                                                                          @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(
                productService.getAllProducts(q, status, newestFirst(page, size, "id"))));
    }
}
