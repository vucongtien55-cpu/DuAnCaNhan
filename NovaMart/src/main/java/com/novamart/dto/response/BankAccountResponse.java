package com.novamart.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BankAccountResponse {

    private Long shopId;
    private String shopName;

    private String bankCode;
    private String bankName;
    private String accountNumber;
    private String accountName;
    private String accountType;

    private String status;   // null: chưa khai báo; UNVERIFIED, PENDING, VERIFIED, REJECTED
    private String note;     // lý do từ chối hoặc vô hiệu

    private String verificationCode;
    private PlatformAccount platform; // tài khoản của sàn để chuyển ngược xác minh

    private List<History> history;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PlatformAccount {
        private String bankName;
        private String accountNumber;
        private String accountName;
        private String qrImage; // mã VietQR có sẵn nội dung là mã xác minh
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class History {
        private String action;
        private String bankName;
        private String accountNumber; // đã che bớt
        private String actorEmail;
        private String ipAddress;
        private String note;
        private LocalDateTime createdAt;
    }
}
