package com.novamart.service.vietqr;

import java.math.BigDecimal;

/** Thông tin đọc được từ một mã VietQR chuyển khoản. */
public record VietQrData(String bankBin,
                         String accountNumber,
                         String serviceType,   // QRIBFTTA (tài khoản) hoặc QRIBFTTC (thẻ)
                         boolean dynamic,
                         BigDecimal amount,    // null nếu mã không ghi số tiền
                         String content) {     // null nếu mã không ghi nội dung

    public static final String TO_ACCOUNT = "QRIBFTTA";
    public static final String TO_CARD = "QRIBFTTC";
}
