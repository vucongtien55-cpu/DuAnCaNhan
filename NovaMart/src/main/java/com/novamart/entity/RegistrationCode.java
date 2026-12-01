package com.novamart.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

// Mã xác minh tài khoản mới. Tách khỏi mã đặt lại mật khẩu để mã này không dùng được cho việc kia
@Entity
@Table(name = "ma_xac_minh_dang_ky")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RegistrationCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nguoi_dung_id", unique = true, nullable = false)
    private User user;

    @Column(name = "ma_bam", nullable = false, length = 100)
    private String codeHash;

    @Column(name = "het_han_luc", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "so_lan_nhap_sai", nullable = false)
    private int failedAttempts;
}
