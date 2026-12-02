package com.novamart.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UpdateProfileRequest {

    @NotBlank(message = "Họ tên không được để trống")
    @Size(max = 150, message = "Họ tên tối đa 150 ký tự")
    private String fullName;

    // Để trống nghĩa là không dùng số điện thoại
    @Pattern(regexp = "^$|" + InputRules.PHONE, message = InputRules.PHONE_MESSAGE)
    private String phone;

    // Chỉ bắt buộc khi đổi số điện thoại (số này dùng để lấy lại mật khẩu)
    private String currentPassword;

    public void setPhone(String phone) {
        this.phone = InputRules.compactPhone(phone);
    }
}
