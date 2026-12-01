package com.novamart.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
//File đặt hàng
public class CheckoutRequest {

    // ID địa chỉ nhận hàng của khách
    @NotNull(message = "Vui lòng chọn địa chỉ giao hàng")
    private Long addressId;

    // Phương thức thanh toán (COD hoặc MOCK_ONLINE)
    @NotBlank(message = "Vui lòng chọn phương thức thanh toán")
    @jakarta.validation.constraints.Pattern(regexp = "COD|MOCK_ONLINE", message = "Phương thức thanh toán không hợp lệ")
    private String paymentMethod;

    // Ghi chú đơn hàng cho người bán (nếu có)
    @jakarta.validation.constraints.Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
    private String note;

    // Mã giảm giá (không bắt buộc)
    @jakarta.validation.constraints.Size(max = 40, message = "Mã giảm giá tối đa 40 ký tự")
    private String couponCode;
}