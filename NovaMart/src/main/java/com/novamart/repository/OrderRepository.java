package com.novamart.repository;

import com.novamart.entity.Order;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {

    // Khóa đơn tổng để các thao tác đổi trạng thái / hủy cùng một đơn phải chạy lần lượt
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> findByIdWithLock(@org.springframework.data.repository.query.Param("id") Long id);

    Page<Order> findByStatus(String status, Pageable pageable);

    // Đếm lượt dùng mã giảm giá (đơn đã hủy không tính)
    boolean existsByCustomerIdAndCouponCodeAndStatusNot(Long customerId, String couponCode, String status);

    long countByCouponCodeAndStatusNot(String couponCode, String status);

    // Tìm đơn hàng tổng theo mã đơn hiển thị (orderCode)
    Optional<Order> findByOrderCode(String orderCode);

    // Lấy lịch sử đơn hàng của khách hàng, sắp xếp mới nhất xếp trước có phân trang
    Page<Order> findByCustomerIdOrderByCreatedAtDesc(Long customerId, Pageable pageable);
}