package com.novamart.controller;

import com.novamart.dto.request.ForgotPasswordRequest;
import com.novamart.dto.request.LoginRequest;
import com.novamart.dto.request.OAuthLoginRequest;
import com.novamart.dto.request.RegisterRequest;
import com.novamart.dto.request.ResetPasswordRequest;
import com.novamart.dto.response.ApiResponse;
import com.novamart.dto.response.AuthResponse;
import com.novamart.service.AuthService;
import jakarta.validation.Valid;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    @Autowired
    private AuthService authService;

    @Value("${oauth.google.client-id:}")
    private String googleClientId;

    @Value("${oauth.facebook.app-id:}")
    private String facebookAppId;

    // Public API: Đăng ký tài khoản Khách hàng mới (ROLE_CUSTOMER)
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<String>> register(@Valid @RequestBody RegisterRequest request) {
        String result = authService.register(request);
        return ResponseEntity.ok(ApiResponse.success(result, null));
    }

    // Public API: Đăng nhập lấy JWT Access Token
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest request) {
        AuthResponse authResponse = authService.login(request);
        return ResponseEntity.ok(ApiResponse.success("Đăng nhập thành công", authResponse));
    }

    // Public API: Yêu cầu đặt lại mật khẩu (tạo token, gửi qua email)
    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<String>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        return ResponseEntity.ok(ApiResponse.success(authService.forgotPassword(request), null));
    }

    // Public API: Đặt lại mật khẩu bằng token
    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<String>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        return ResponseEntity.ok(ApiResponse.success(authService.resetPassword(request), null));
    }

    // Public API: Đăng nhập bằng Google/Facebook (client gửi token của nhà cung cấp)
    @PostMapping("/oauth/login")
    public ResponseEntity<ApiResponse<AuthResponse>> oauthLogin(@Valid @RequestBody OAuthLoginRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Đăng nhập thành công", authService.oauthLogin(request)));
    }

    // Public API: Cấu hình công khai cho nút đăng nhập Google/Facebook (chỉ ID, không có secret)
    @GetMapping("/oauth/config")
    public ResponseEntity<ApiResponse<Map<String, String>>> oauthConfig() {
        Map<String, String> cfg = new HashMap<>();
        cfg.put("googleClientId", googleClientId);
        cfg.put("facebookAppId", facebookAppId);
        return ResponseEntity.ok(ApiResponse.success("OK", cfg));
    }
}
