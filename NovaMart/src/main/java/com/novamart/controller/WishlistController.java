package com.novamart.controller;

import com.novamart.dto.response.ApiResponse;
import com.novamart.entity.Product;
import com.novamart.entity.User;
import com.novamart.entity.WishlistItem;
import com.novamart.exception.ResourceNotFoundException;
import com.novamart.repository.ProductRepository;
import com.novamart.repository.UserRepository;
import com.novamart.repository.WishlistItemRepository;
import com.novamart.service.ProductService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Objects;

// Sản phẩm yêu thích của người đang đăng nhập
@RestController
@RequestMapping("/api/v1/wishlist")
public class WishlistController {

    @Autowired
    private WishlistItemRepository wishlistRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProductService productService;

    private User currentUser(Authentication authentication) {
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<Object>>> list(Authentication authentication) {
        // Sản phẩm đã ẩn hoặc xóa không hiện, nhưng vẫn giữ trong danh sách phòng khi bán lại
        List<Object> products = wishlistRepository.findByUserIdOrderByCreatedAtDesc(currentUser(authentication).getId())
                .stream()
                .map(item -> {
                    try {
                        return (Object) productService.getProductById(item.getProduct().getId());
                    } catch (ResourceNotFoundException unavailable) {
                        return null;
                    }
                })
                .filter(Objects::nonNull)
                .toList();
        return ResponseEntity.ok(ApiResponse.success(products));
    }

    @PutMapping("/{productId}")
    public ResponseEntity<ApiResponse<Void>> add(Authentication authentication, @PathVariable Long productId) {
        User user = currentUser(authentication);
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm"));
        if (wishlistRepository.findByUserIdAndProductId(user.getId(), productId).isEmpty()) {
            wishlistRepository.save(WishlistItem.builder().user(user).product(product).build());
        }
        return ResponseEntity.ok(ApiResponse.success("Đã thêm vào yêu thích", null));
    }

    @DeleteMapping("/{productId}")
    public ResponseEntity<ApiResponse<Void>> remove(Authentication authentication, @PathVariable Long productId) {
        wishlistRepository.findByUserIdAndProductId(currentUser(authentication).getId(), productId)
                .ifPresent(wishlistRepository::delete);
        return ResponseEntity.ok(ApiResponse.success("Đã bỏ khỏi yêu thích", null));
    }
}
