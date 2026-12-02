package com.novamart.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "nguoi_dung")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "email", unique = true, nullable = false, length = 255)
    private String email;

    @Column(name = "mat_khau", nullable = false, length = 255)
    private String password;

    @Column(name = "ho_ten", nullable = false, length = 150)
    private String fullName;

    @Column(name = "so_dien_thoai", length = 20)
    private String phone;

    @Column(name = "duong_dan_anh_da_dien", length = 500)
    private String avatarUrl;

    @Column(name = "trang_thai", nullable = false, length = 20)
    private String status; // ACTIVE, LOCKED, PENDING

    @Column(name = "da_xac_minh_email", nullable = false)
    private boolean emailVerified = false;

    // Tăng lên khi đăng xuất/khóa tài khoản để vô hiệu hóa mọi JWT đã cấp trước đó.
    // Có default 0 để ddl-auto=update thêm cột được vào bảng đã có dữ liệu.
    @Column(name = "phien_ban_token", nullable = false, columnDefinition = "integer default 0")
    private int tokenVersion;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "nguoi_dung_vai_tro",
            joinColumns = @JoinColumn(name = "nguoi_dung_id"),
            inverseJoinColumns = @JoinColumn(name = "vai_tro_id")
    )
    private Set<Role> roles = new HashSet<>();

    // ===== THÔNG TIN ĐĂNG NHẬP THẤT BẠI & KHÓA TÀI KHOẢN =====
    /** Số lần đăng nhập sai liên tiếp */
    @Column(name = "so_lan_dang_nhap_sai", nullable = false, columnDefinition = "integer default 0")
    private int failedLoginAttempts = 0;

    /** Thời điểm tài khoản bị khóa do sai mật khẩu */
    @Column(name = "thoi_gian_khoa")
    private LocalDateTime lockedAt;

    // ===== QUÊN MẬT KHẨU =====
    /** Token reset mật khẩu (UUID) */
    @Column(name = "token_dat_lai_mat_khau", length = 100)
    private String passwordResetToken;

    /** Thời hạn token reset mật khẩu (30 phút) */
    @Column(name = "han_token_dat_lai")
    private LocalDateTime passwordResetTokenExpiry;

    // ===== ĐĂNG NHẬP MẠNG XÃ HỘI =====
    /** Nhà cung cấp OAuth2: google, facebook, local */
    @Column(name = "nha_cung_cap_oauth", length = 30)
    private String oauthProvider;

    /** ID người dùng từ nhà cung cấp OAuth2 */
    @Column(name = "oauth_provider_id", length = 255)
    private String oauthProviderId;

    @Column(name = "ngay_tao", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "ngay_cap_nhat")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
        if (this.status == null) this.status = "ACTIVE";
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}