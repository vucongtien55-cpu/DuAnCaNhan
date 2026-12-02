package com.novamart.dto.request;

import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class CouponRequest {

    @NotBlank(message = "Mã giảm giá không được để trống")
    @Pattern(regexp = "^\\s*[A-Za-z0-9_-]{3,40}\\s*$", message = "Mã gồm 3-40 chữ cái không dấu, số, _ hoặc -")
    private String code;

    @NotNull(message = "Vui lòng chọn loại giảm giá")
    @Pattern(regexp = "PERCENT|AMOUNT", message = "Loại giảm giá không hợp lệ")
    private String type;

    @NotNull(message = "Vui lòng nhập mức giảm")
    @DecimalMin(value = "1", message = "Mức giảm phải từ 1")
    @Digits(integer = 15, fraction = 2, message = "Mức giảm quá lớn")
    private BigDecimal value;

    @DecimalMin(value = "0", message = "Giá trị tối thiểu không được âm")
    @Digits(integer = 15, fraction = 2, message = "Giá trị tối thiểu quá lớn")
    private BigDecimal minOrder;

    @DecimalMin(value = "1", message = "Mức giảm tối đa phải từ 1")
    @Digits(integer = 15, fraction = 2, message = "Mức giảm tối đa quá lớn")
    private BigDecimal maxDiscount;

    private LocalDateTime expiresAt;

    @Min(value = 1, message = "Số lượt dùng phải từ 1")
    private Integer usageLimit;
}
