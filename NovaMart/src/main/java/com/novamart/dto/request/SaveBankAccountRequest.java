package com.novamart.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class SaveBankAccountRequest {

    @NotBlank(message = "Vui lòng chọn ngân hàng")
    private String bankCode;

    @NotBlank(message = "Vui lòng nhập số tài khoản")
    private String accountNumber;

    @NotBlank(message = "Vui lòng nhập tên chủ tài khoản")
    @Pattern(regexp = "^[A-Za-z0-9 ]{2,50}$", message = "Tên chủ tài khoản viết không dấu, tối đa 50 ký tự")
    private String accountName;

    @NotBlank(message = "Loại tài khoản không được để trống")
    private String accountType; // QRIBFTTA hoặc QRIBFTTC

    // Đổi nơi nhận tiền là thao tác nhạy cảm: phải nhập lại mật khẩu đăng nhập
    @NotBlank(message = "Vui lòng nhập mật khẩu để đổi tài khoản nhận tiền")
    private String password;
}
