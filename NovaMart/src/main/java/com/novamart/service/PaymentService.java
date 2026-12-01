package com.novamart.service;

import com.novamart.dto.response.PaymentResponse;
import com.novamart.entity.Payment;

import java.math.BigDecimal;

public interface PaymentService {

    // Tạo bản ghi thanh toán khởi tạo cho đơn hàng tổng
    Payment createPayment(Long orderId, String method, BigDecimal amount);

    // Admin / Shipper xác nhận đã thu tiền đơn hàng COD
    PaymentResponse markCodAsCollected(Long orderId);

    // Admin ghi nhận đã hoàn phần tiền đang chờ hoàn
    PaymentResponse markRefunded(Long orderId);

    // Cập nhật thanh toán sau khi các đơn con đổi trạng thái (hủy, giao xong)
    void syncWithShopOrders(com.novamart.entity.Order order, java.util.List<com.novamart.entity.ShopOrder> shopOrders);
}
