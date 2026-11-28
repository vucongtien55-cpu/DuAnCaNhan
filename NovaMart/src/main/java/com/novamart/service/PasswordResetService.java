package com.novamart.service;

import com.novamart.dto.request.ForgotPasswordRequest;
import com.novamart.dto.request.ResetPasswordRequest;
import com.novamart.dto.request.VerifyResetCodeRequest;

public interface PasswordResetService {

    // Tạo và gửi mã. Báo lỗi rõ nếu email/số điện thoại chưa đăng ký tài khoản
    // Trả về mã vừa tạo; controller quyết định có được lộ ra ngoài hay không (chỉ khi demo trên máy phát triển)
    String requestCode(ForgotPasswordRequest request, String clientIp);

    // Kiểm tra mã (chưa tiêu thụ mã)
    void verifyCode(VerifyResetCodeRequest request);

    // Kiểm tra lại mã, đổi mật khẩu, hủy mã và thu hồi mọi token cũ
    void resetPassword(ResetPasswordRequest request);
}
