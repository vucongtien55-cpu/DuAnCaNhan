package com.novamart.repository;

import com.novamart.entity.Product;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Điều kiện tìm kiếm sản phẩm công khai. Tham số để trống thì bỏ qua điều kiện đó.
 */
public final class ProductSpecifications {

    private ProductSpecifications() {
    }

    public static Specification<Product> publicSearch(String keyword, Long categoryId, String categorySlug,
                                                      Long shopId, BigDecimal minPrice, BigDecimal maxPrice) {
        return (root, query, cb) -> {
            List<Predicate> where = new ArrayList<>();
            // Chỉ sản phẩm đang bán của gian hàng đang hoạt động
            where.add(cb.equal(root.get("status"), "ACTIVE"));
            where.add(cb.equal(root.get("shop").get("status"), "ACTIVE"));

            if (keyword != null && !keyword.isBlank()) {
                // Người dùng gõ % hoặc _ thì tìm đúng ký tự đó
                String like = "%" + keyword.trim().toLowerCase(Locale.ROOT)
                        .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                where.add(cb.or(
                        cb.like(cb.lower(root.get("name")), like, '\\'),
                        cb.like(cb.lower(root.get("description")), like, '\\')));
            }
            if (categoryId != null) {
                where.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (categorySlug != null && !categorySlug.isBlank()) {
                where.add(cb.equal(root.get("category").get("slug"), categorySlug));
            }
            if (shopId != null) {
                where.add(cb.equal(root.get("shop").get("id"), shopId));
            }
            if (minPrice != null) {
                where.add(cb.greaterThanOrEqualTo(root.get("lowestPrice"), minPrice));
            }
            if (maxPrice != null) {
                where.add(cb.lessThanOrEqualTo(root.get("lowestPrice"), maxPrice));
            }
            return cb.and(where.toArray(Predicate[]::new));
        };
    }
}
