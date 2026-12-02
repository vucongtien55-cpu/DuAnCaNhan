package com.novamart.service;

import com.novamart.dto.request.ChangePasswordRequest;
import com.novamart.dto.request.UpdateProfileRequest;
import com.novamart.dto.response.UserResponse;

public interface UserService {

    // Lấy thông tin tài khoản cá nhân của người dùng đang đăng nhập
    UserResponse getCurrentUserProfile(String email);

    // Sửa họ tên và số điện thoại (email là định danh đăng nhập nên không sửa)
    UserResponse updateProfile(String email, UpdateProfileRequest request, String clientIp);

    // Đổi mật khẩu: thu hồi mọi token cũ, trả về token mới cho phiên đang dùng
    String changePassword(String email, ChangePasswordRequest request, String clientIp);

    // Admin: tìm người dùng theo email hoặc họ tên
    org.springframework.data.domain.Page<UserResponse> searchUsers(String keyword,
                                                                   org.springframework.data.domain.Pageable pageable);

    // Admin: khóa / mở khóa tài khoản
    UserResponse setLocked(String adminEmail, Long userId, boolean locked);
}
