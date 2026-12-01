package com.novamart.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "ma_giam_gia")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Coupon {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ma", nullable = false, unique = true, length = 40)
    private String code;

    @Column(name = "loai", nullable = false, length = 10)
    private String type; // PERCENT hoặc AMOUNT

    @Column(name = "gia_tri", nullable = false, precision = 19, scale = 2)
    private BigDecimal value;

    @Column(name = "don_toi_thieu", nullable = false, precision = 19, scale = 2)
    private BigDecimal minOrder;

    @Column(name = "giam_toi_da", precision = 19, scale = 2)
    private BigDecimal maxDiscount;

    @Column(name = "het_han_luc", nullable = true)
    private LocalDateTime expiresAt;

    @Column(name = "so_luot_toi_da", nullable = true)
    private Integer usageLimit;

    @Column(name = "dang_hoat_dong", nullable = false)
    private boolean active;

    @Column(name = "ngay_tao", updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}
