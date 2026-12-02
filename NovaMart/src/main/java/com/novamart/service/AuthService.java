package com.novamart.service;

import com.novamart.dto.request.ForgotPasswordRequest;
import com.novamart.dto.request.LoginRequest;
import com.novamart.dto.request.OAuthLoginRequest;
import com.novamart.dto.request.RegisterRequest;
import com.novamart.dto.request.ResetPasswordRequest;
import com.novamart.dto.response.AuthResponse;

public interface AuthService {

    // Đăng ký tài khoản khách hàng (ROLE_CUSTOMER)
    String register(RegisterRequest request);

    // Đăng nhập hệ thống và trả về JWT Token
    AuthResponse login(LoginRequest request);

    // Gửi email chứa link đặt lại mật khẩu
    String forgotPassword(ForgotPasswordRequest request);

    // Đặt lại mật khẩu bằng token hợp lệ
    String resetPassword(ResetPasswordRequest request);

    // Admin mở khóa tài khoản bị khóa do sai mật khẩu nhiều lần
    String unlockAccount(Long userId);

    // Đăng nhập/đăng ký bằng Google hoặc Facebook (server tự xác minh token)
    AuthResponse oauthLogin(OAuthLoginRequest request);
}