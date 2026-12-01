package com.novamart.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

// Kết quả đọc ảnh QR để người bán xem lại trước khi lưu (chưa ghi gì vào database)
@Data
@AllArgsConstructor
public class BankQrPreviewResponse {
    private String bankCode;
    private String bankName;
    private String accountNumber;
    private String accountType;
}
