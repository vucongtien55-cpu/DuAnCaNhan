package com.novamart.service;

import com.novamart.dto.request.LoginRequest;
import com.novamart.dto.request.RegisterRequest;
import com.novamart.dto.response.AuthResponse;

public interface AuthService {

    // Đăng ký tài khoản khách hàng (ROLE_CUSTOMER)
    String register(RegisterRequest request);

    // Đăng nhập hệ thống và trả về JWT Token (clientIp dùng để chống dò mật khẩu)
    AuthResponse login(LoginRequest request, String clientIp);

    // Đăng xuất: thu hồi toàn bộ token đã cấp cho tài khoản
    void logout(String email);
}
