package com.novamart.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
//File đăng nhập
public class LoginRequest {

    // Email đăng nhập
    @NotBlank(message = "Email không được để trống")
    @Email(message = "Email không đúng định dạng")
    @Size(max = 255, message = "Email tối đa 255 ký tự")
    private String email;

    // Mật khẩu đăng nhập (không ép độ dài tối thiểu để tài khoản cũ dùng mật khẩu 6 ký tự vẫn đăng nhập được)
    @NotBlank(message = "Mật khẩu không được để trống")
    private String password;
}