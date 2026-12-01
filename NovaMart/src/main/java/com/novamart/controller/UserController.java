package com.novamart.controller;

import com.novamart.dto.request.ChangePasswordRequest;
import com.novamart.dto.request.UpdateProfileRequest;
import com.novamart.dto.response.ApiResponse;
import com.novamart.dto.response.UserResponse;
import com.novamart.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    @Autowired
    private UserService userService;

    /**
     * User API: Lấy thông tin hồ sơ tài khoản của người dùng đang đăng nhập
     * Thông tin Email được trích xuất trực tiếp từ JWT Access Token trong Header.
     */
    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserResponse>> getCurrentUserProfile(Authentication authentication) {
        UserResponse user = userService.getCurrentUserProfile(authentication.getName());
        return ResponseEntity.ok(ApiResponse.success("Lấy thông tin tài khoản thành công", user));
    }

    // User API: Sửa họ tên và số điện thoại
    @PutMapping("/me")
    public ResponseEntity<ApiResponse<UserResponse>> updateProfile(Authentication authentication,
                                                                   @Valid @RequestBody UpdateProfileRequest request,
                                                                   HttpServletRequest httpRequest) {
        UserResponse user = userService.updateProfile(authentication.getName(), request, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.success("Cập nhật hồ sơ thành công", user));
    }

    // User API: Đổi mật khẩu; trả về token mới vì mọi token cũ bị thu hồi
    @PostMapping("/me/password")
    public ResponseEntity<ApiResponse<Map<String, String>>> changePassword(Authentication authentication,
                                                                           @Valid @RequestBody ChangePasswordRequest request,
                                                                           HttpServletRequest httpRequest) {
        String token = userService.changePassword(authentication.getName(), request, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.success("Đổi mật khẩu thành công", Map.of("accessToken", token)));
    }
}
