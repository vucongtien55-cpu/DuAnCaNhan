package com.novamart.controller;

import com.novamart.dto.request.LoginRequest;
import com.novamart.dto.request.RegisterRequest;
import com.novamart.dto.response.ApiResponse;
import com.novamart.dto.response.AuthResponse;
import com.novamart.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    @Autowired
    private AuthService authService;

    @Autowired
    private com.novamart.service.PasswordResetService passwordResetService;

    // Public API: Quên mật khẩu - bước 1, yêu cầu mã xác minh qua email hoặc số điện thoại
    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Object>> forgotPassword(
            @Valid @RequestBody com.novamart.dto.request.ForgotPasswordRequest request,
            HttpServletRequest httpRequest) {
        String code = passwordResetService.requestCode(request, httpRequest.getRemoteAddr());
        // CHẾ ĐỘ DEMO: trả mã về giao diện. Ai thấy mã là đổi được mật khẩu tài khoản đó,
        // nên phải bật cờ VÀ request đến từ chính máy đang chạy ứng dụng.
        // Có header chuyển tiếp nghĩa là đi qua reverse proxy: người gọi thật có thể ở máy khác
        boolean proxied = httpRequest.getHeader("X-Forwarded-For") != null
                || httpRequest.getHeader("Forwarded") != null
                || httpRequest.getHeader("X-Real-IP") != null;
        Object data = showResetCode && !proxied && isLoopback(httpRequest.getRemoteAddr())
                ? java.util.Map.of("devCode", code)
                : null;
        return ResponseEntity.ok(ApiResponse.success("Mã xác minh đã được gửi.", data));
    }

    @org.springframework.beans.factory.annotation.Value("${app.password-reset.show-code:false}")
    private boolean showResetCode;

    @jakarta.annotation.PostConstruct
    void warnWhenDemoModeIsOn() {
        if (showResetCode) {
            org.slf4j.LoggerFactory.getLogger(AuthController.class).warn(
                    "CHẾ ĐỘ DEMO đang bật: mã đặt lại mật khẩu hiện trên giao diện. Đặt PASSWORD_RESET_SHOW_CODE=false trước khi triển khai!");
        }
    }

    private boolean isLoopback(String address) {
        try {
            return java.net.InetAddress.getByName(address).isLoopbackAddress();
        } catch (java.net.UnknownHostException e) {
            return false;
        }
    }

    // Public API: Quên mật khẩu - bước 2, kiểm tra mã xác minh
    @PostMapping("/verify-reset-code")
    public ResponseEntity<ApiResponse<Object>> verifyResetCode(
            @Valid @RequestBody com.novamart.dto.request.VerifyResetCodeRequest request) {
        passwordResetService.verifyCode(request);
        return ResponseEntity.ok(ApiResponse.success("Xác minh thành công", null));
    }

    // Public API: Quên mật khẩu - bước 3, đặt mật khẩu mới
    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<Object>> resetPassword(
            @Valid @RequestBody com.novamart.dto.request.ResetPasswordRequest request) {
        passwordResetService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.success("Đặt lại mật khẩu thành công", null));
    }

    // Public API: Đăng ký tài khoản Khách hàng mới (ROLE_CUSTOMER)
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<String>> register(@Valid @RequestBody RegisterRequest request) {
        String result = authService.register(request);
        return ResponseEntity.ok(ApiResponse.success(result, null));
    }

    // Public API: Đăng nhập lấy JWT Access Token
    // Dùng getRemoteAddr() thay vì X-Forwarded-For vì header này client tự sửa được
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest request,
                                                           HttpServletRequest httpRequest) {
        AuthResponse authResponse = authService.login(request, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.success("Đăng nhập thành công", authResponse));
    }

    // User API: Đăng xuất, thu hồi token hiện tại (yêu cầu đã đăng nhập)
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Object>> logout(Authentication authentication) {
        authService.logout(authentication.getName());
        return ResponseEntity.ok(ApiResponse.success("Đăng xuất thành công", null));
    }
}
