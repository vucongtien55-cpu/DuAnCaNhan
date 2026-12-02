package com.novamart.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "lich_su_tai_khoan_ngan_hang")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class BankAccountHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "gian_hang_id", nullable = false)
    private Shop shop;

    // CHANGED, REMOVED, SUBMITTED, APPROVED, REJECTED, REVOKED
    @Column(name = "hanh_dong", nullable = false, length = 12)
    private String action;

    @Column(name = "ma_ngan_hang", length = 6)
    private String bankCode;

    @Column(name = "so_tai_khoan", length = 19)
    private String accountNumber;

    @Column(name = "ten_chu_tai_khoan", length = 50)
    private String accountName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nguoi_thuc_hien_id", nullable = false)
    private User actor;

    @Column(name = "dia_chi_ip", length = 45)
    private String ipAddress;

    @Column(name = "ghi_chu", length = 500)
    private String note;

    @Column(name = "ngay_tao", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}
