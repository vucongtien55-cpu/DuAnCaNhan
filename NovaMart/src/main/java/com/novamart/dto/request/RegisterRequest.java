package com.novamart.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
//File đăng ký tài khoản
public class RegisterRequest {

    // Email đăng nhập, bắt buộc chuẩn định dạng email (cột email tối đa 255 ký tự)
    @NotBlank(message = "Email không được để trống")
    @Email(message = "Email không đúng định dạng")
    @Size(max = 255, message = "Email tối đa 255 ký tự")
    private String email;

    // Mật khẩu đăng ký: 8-72 ký tự, có ít nhất 1 chữ cái và 1 chữ số
    @NotBlank(message = "Mật khẩu không được để trống")
    @Size(min = 8, max = 72, message = "Mật khẩu phải từ 8 đến 72 ký tự")
    @Pattern(regexp = "^(?=.*\\p{L})(?=.*\\d).+$", message = "Mật khẩu phải có ít nhất 1 chữ cái và 1 chữ số")
    private String password;

    // Họ và tên người dùng (cột ho_ten tối đa 150 ký tự)
    @NotBlank(message = "Họ tên không được để trống")
    @Size(max = 150, message = "Họ tên tối đa 150 ký tự")
    private String fullName;

    // Số điện thoại liên hệ (tùy chọn): 0xxxxxxxxx hoặc +84xxxxxxxxx
    @Pattern(regexp = "^$|^(0|\\+84)\\d{9,10}$", message = "Số điện thoại không hợp lệ")
    private String phone;
}
