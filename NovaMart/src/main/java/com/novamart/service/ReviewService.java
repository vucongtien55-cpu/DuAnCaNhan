package com.novamart.service;

import com.novamart.dto.request.ReviewRequest;
import com.novamart.entity.Product;
import com.novamart.entity.Review;
import com.novamart.entity.User;
import com.novamart.exception.BadRequestException;
import com.novamart.exception.ResourceNotFoundException;
import com.novamart.repository.OrderItemRepository;
import com.novamart.repository.ProductRepository;
import com.novamart.repository.ReviewRepository;
import com.novamart.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class ReviewService {

    @Autowired
    private ReviewRepository reviewRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private UserRepository userRepository;

    @Transactional(readOnly = true)
    public Map<String, Object> listForProduct(Long productId) {
        List<Map<String, Object>> reviews = reviewRepository.findByProductIdOrderByCreatedAtDesc(productId).stream()
                .map(review -> Map.<String, Object>of(
                        "id", review.getId(),
                        "author", review.getUser().getFullName(),
                        "rating", review.getRating(),
                        "comment", review.getComment() == null ? "" : review.getComment(),
                        "createdAt", review.getCreatedAt()))
                .toList();
        Double average = reviewRepository.averageRating(productId);
        return Map.of("average", average == null ? 0 : Math.round(average * 10) / 10.0,
                "count", reviews.size(), "reviews", reviews);
    }

    // Chỉ người đã nhận hàng mới được đánh giá; đánh giá lại thì sửa đánh giá cũ
    @Transactional
    public void save(String email, Long productId, ReviewRequest request) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm"));
        if (!orderItemRepository.existsByShopOrder_Order_Customer_IdAndShopOrder_StatusAndVariant_Product_Id(
                user.getId(), "DELIVERED", productId)) {
            throw new BadRequestException("Bạn chỉ đánh giá được sản phẩm đã nhận hàng!");
        }
        Review review = reviewRepository.findByUserIdAndProductId(user.getId(), productId)
                .orElseGet(() -> Review.builder().user(user).product(product).build());
        review.setRating(request.getRating());
        review.setComment(request.getComment() == null ? null : request.getComment().trim());
        reviewRepository.save(review);
    }

    @Transactional
    public void delete(Long reviewId) {
        reviewRepository.deleteById(reviewId);
    }
}
