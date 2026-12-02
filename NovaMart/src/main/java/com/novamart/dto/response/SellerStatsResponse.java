package com.novamart.dto.response;

import java.math.BigDecimal;

// Số liệu tổng quan của một gian hàng
public record SellerStatsResponse(BigDecimal revenue, long pendingOrders, long activeProducts, long lowStockVariants) {
}
