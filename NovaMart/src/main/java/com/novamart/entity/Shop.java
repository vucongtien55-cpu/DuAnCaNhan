package com.novamart.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "gian_hang")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class Shop {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chu_so_huu_id", unique = true, nullable = false)
    private User owner;

    @Column(name = "ten_gian_hang", unique = true, nullable = false, length = 150)
    private String name;

    @Column(name = "duong_dan_dinh_danh", unique = true, nullable = false, length = 180)
    private String slug;

    @Column(name = "mo_ta", columnDefinition = "TEXT")
    private String description;

    @Column(name = "duong_dan_logo", length = 500)
    private String logoUrl;

    @Column(name = "so_dien_thoai_lien_he", length = 20)
    private String contactPhone;

    @Column(name = "trang_thai", nullable = false, length = 20)
    private String status; // PENDING, ACTIVE, REJECTED, SUSPENDED

    // Tài khoản nhận tiền chuyển khoản (mã BIN ngân hàng theo NAPAS)
    @Column(name = "ma_ngan_hang", length = 6)
    private String bankCode;

    @Column(name = "so_tai_khoan", length = 19)
    private String bankAccountNumber;

    @Column(name = "ten_chu_tai_khoan", length = 50)
    private String bankAccountName;

    @Column(name = "loai_tai_khoan", length = 8)
    private String bankAccountType; // QRIBFTTA, QRIBFTTC

    @Column(name = "trang_thai_tai_khoan", length = 12)
    private String bankStatus; // UNVERIFIED, PENDING, VERIFIED, REJECTED

    @Column(name = "ma_xac_minh_tk", length = 12)
    private String bankVerificationCode;

    @Column(name = "ghi_chu_tai_khoan", length = 500)
    private String bankNote;

    // Chỉ tài khoản đã xác minh mới được nhận chuyển khoản
    public boolean acceptsTransfer() {
        return "VERIFIED".equals(bankStatus) && bankCode != null && bankAccountNumber != null
                && bankAccountName != null && bankAccountType != null;
    }

    @Column(name = "ghi_chu_quan_tri", length = 500)
    private String adminNote;

    @Column(name = "ngay_phe_duyet")
    private LocalDateTime approvedAt;

    @Column(name = "ngay_tao", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "ngay_cap_nhat")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
        if (this.status == null) this.status = "PENDING";
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}