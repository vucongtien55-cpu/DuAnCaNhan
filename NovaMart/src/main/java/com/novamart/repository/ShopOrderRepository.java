package com.novamart.repository;

import com.novamart.entity.ShopOrder;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ShopOrderRepository extends JpaRepository<ShopOrder, Long> {

    // Ẩn QR của các đơn chưa trả tiền đang trỏ tới tài khoản bị vô hiệu
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("UPDATE ShopOrder so SET so.transferDisabled = true "
            + "WHERE so.shop.id = :shopId AND so.transferBankCode = :bank AND so.transferAccountNumber = :account "
            + "AND so.paymentReceivedAt IS NULL")
    void disableTransfers(@org.springframework.data.repository.query.Param("shopId") Long shopId,
                          @org.springframework.data.repository.query.Param("bank") String bankCode,
                          @org.springframework.data.repository.query.Param("account") String accountNumber);

    // Chỉ lấy ID đơn tổng (không nạp entity) để khóa đơn tổng trước khi đọc trạng thái đơn con
    @org.springframework.data.jpa.repository.Query("SELECT s.order.id FROM ShopOrder s WHERE s.id = :id")
    Optional<Long> findOrderIdById(@org.springframework.data.repository.query.Param("id") Long id);

    // Doanh thu: tổng tiền người bán nhận từ các đơn đã giao
    @org.springframework.data.jpa.repository.Query(
            "SELECT COALESCE(SUM(s.sellerAmount), 0) FROM ShopOrder s WHERE s.shop.id = :shopId AND s.status = 'DELIVERED'")
    java.math.BigDecimal sumDeliveredRevenue(@org.springframework.data.repository.query.Param("shopId") Long shopId);

    long countByShopIdAndStatusIn(Long shopId, java.util.Collection<String> statuses);

    // Tìm đơn hàng con của Shop theo mã shopOrderCode
    Optional<ShopOrder> findByShopOrderCode(String shopOrderCode);

    // Lấy tất cả các đơn hàng con thuộc về một đơn hàng tổng
    List<ShopOrder> findByOrderId(Long orderId);

    // Lấy danh sách đơn hàng con cần xử lý của một Shop, sắp xếp từ mới đến cũ
    Page<ShopOrder> findByShopIdOrderByCreatedAtDesc(Long shopId, Pageable pageable);
}