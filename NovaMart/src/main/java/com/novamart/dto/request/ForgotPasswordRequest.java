package com.novamart.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ForgotPasswordRequest {

    @NotNull(message = "Vui lòng chọn cách xác minh")
    private ResetChannel channel;

    @NotBlank(message = "Vui lòng nhập email hoặc số điện thoại")
    @Size(max = 255, message = "Thông tin nhập vào quá dài")
    private String identifier;
}
