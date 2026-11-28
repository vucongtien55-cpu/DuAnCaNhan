package com.novamart.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Mã xác minh đặt lại mật khẩu. Mỗi người dùng chỉ có tối đa 1 mã đang hiệu lực.
 * Chỉ lưu bản băm BCrypt của mã, không lưu mã gốc.
 */
@Entity
@Table(name = "ma_dat_lai_mat_khau")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PasswordResetCode {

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
