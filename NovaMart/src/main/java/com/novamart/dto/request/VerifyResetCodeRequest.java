package com.novamart.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class VerifyResetCodeRequest extends ForgotPasswordRequest {

    @NotBlank(message = "Vui lòng nhập mã xác minh")
    @Pattern(regexp = "^\\d{6}$", message = "Mã xác minh gồm 6 chữ số")
    private String code;
}
