package com.novamart.service;

import com.novamart.dto.request.CreateProductRequest;
import com.novamart.dto.response.ProductResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ProductService {

    // Public: Xem danh sách sản phẩm đang bán có phân trang
    Page<ProductResponse> getActiveProducts(
            org.springframework.data.jpa.domain.Specification<com.novamart.entity.Product> filter, Pageable pageable);

    // Public: Xem chi tiết sản phẩm theo ID
    ProductResponse getProductById(Long productId);

    // Seller: Đăng sản phẩm mới kèm các biến thể (variants) và khởi tạo tồn kho
    ProductResponse createProduct(String sellerEmail, CreateProductRequest request);

    // Seller: Lấy danh sách sản phẩm thuộc Shop của mình
    Page<ProductResponse> getMyShopProducts(String sellerEmail, Pageable pageable);

    // Seller: Sửa sản phẩm; biến thể bị bỏ khỏi danh sách sẽ ngừng bán
    ProductResponse updateProduct(String sellerEmail, Long productId, CreateProductRequest request);

    // Seller: Xóa sản phẩm (ẩn vĩnh viễn, giữ lịch sử đơn hàng)
    void deleteProduct(String sellerEmail, Long productId);

    // Seller / Admin: Thay đổi trạng thái sản phẩm (DRAFT, ACTIVE, INACTIVE)
    // note: lý do Admin từ chối sản phẩm
    ProductResponse updateProductStatus(String sellerEmail, Long productId, String status, String note);

    // Admin: mọi sản phẩm chưa xóa trên sàn
    Page<ProductResponse> getAllProducts(String keyword, String status, Pageable pageable);
}