package com.novamart.controller;

import com.novamart.dto.request.ForgotPasswordRequest;
import com.novamart.dto.request.LoginRequest;
import com.novamart.dto.request.OAuthLoginRequest;
import com.novamart.dto.request.RegisterRequest;
import com.novamart.dto.request.ResetPasswordRequest;
import com.novamart.dto.response.ApiResponse;
import com.novamart.dto.response.AuthResponse;
import com.novamart.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    @Autowired
    private AuthService authService;

<<<<<<< HEAD
    @Value("${oauth.google.client-id:}")
    private String googleClientId;

    @Value("${oauth.facebook.app-id:}")
    private String facebookAppId;
=======
    @Autowired
    private com.novamart.service.PasswordResetService passwordResetService;

    // Public API: Quên mật khẩu - bước 1, yêu cầu mã xác minh qua email hoặc số điện thoại
    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<Object>> forgotPassword(
            @Valid @RequestBody com.novamart.dto.request.ForgotPasswordRequest request,
            HttpServletRequest httpRequest) {
        String code = passwordResetService.requestCode(request, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.success("Mã xác minh đã được gửi.", demoData(code, httpRequest)));
    }

    // CHẾ ĐỘ DEMO: trả mã về giao diện. Ai thấy mã là làm được việc của chủ tài khoản,
    // nên phải bật cờ VÀ request đến từ chính máy đang chạy ứng dụng.
    // Có header chuyển tiếp nghĩa là đi qua reverse proxy: người gọi thật có thể ở máy khác
    private java.util.Map<String, Object> demoData(String code, HttpServletRequest httpRequest) {
        boolean proxied = httpRequest.getHeader("X-Forwarded-For") != null
                || httpRequest.getHeader("Forwarded") != null
                || httpRequest.getHeader("X-Real-IP") != null;
        return showResetCode && !proxied && isLoopback(httpRequest.getRemoteAddr())
                ? java.util.Map.of("devCode", code)
                : null;
    }

    @Autowired
    private com.novamart.service.RegistrationVerificationService verificationService;

    // Public API: xác minh tài khoản mới bằng mã
    @PostMapping("/verify-email")
    public ResponseEntity<ApiResponse<Object>> verifyEmail(@RequestBody java.util.Map<String, String> body) {
        verificationService.verify(body.get("email"), String.valueOf(body.get("code")));
        return ResponseEntity.ok(ApiResponse.success("Xác minh tài khoản thành công", null));
    }

    // Public API: gửi lại mã xác minh tài khoản
    @PostMapping("/resend-verification")
    public ResponseEntity<ApiResponse<Object>> resendVerification(@RequestBody java.util.Map<String, String> body,
                                                                  HttpServletRequest httpRequest) {
        String code = verificationService.issueCode(body.get("email"), httpRequest.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.success("Mã xác minh đã được gửi.", demoData(code, httpRequest)));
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
>>>>>>> 02a60526ee36756cf5a9221bdf2dc09bfeac08d1

    // Public API: Đăng ký tài khoản Khách hàng mới (ROLE_CUSTOMER)
    @PostMapping("/register")
    public ResponseEntity<ApiResponse<Object>> register(@Valid @RequestBody RegisterRequest request,
                                                        HttpServletRequest httpRequest) {
        String result = authService.register(request);
        if (!verificationService.isRequired()) {
            return ResponseEntity.ok(ApiResponse.success(result, null));
        }
        java.util.Map<String, Object> data = new java.util.HashMap<>();
        data.put("verificationRequired", true);
        try {
            java.util.Map<String, Object> demo = demoData(
                    verificationService.issueCode(request.getEmail(), httpRequest.getRemoteAddr()), httpRequest);
            if (demo != null) {
                data.putAll(demo);
            }
        } catch (com.novamart.exception.TooManyRequestsException e) {
            // Tài khoản đã tạo xong; người dùng bấm "Gửi lại mã" sau
        }
        return ResponseEntity.ok(ApiResponse.success(result, data));
    }

    // Public API: Đăng nhập lấy JWT Access Token
    // Dùng getRemoteAddr() thay vì X-Forwarded-For vì header này client tự sửa được
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest request,
                                                           HttpServletRequest httpRequest) {
        AuthResponse authResponse = authService.login(request, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(ApiResponse.success("Đăng nhập thành công", authResponse));
    }

<<<<<<< HEAD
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
=======
    // User API: Đăng xuất, thu hồi token hiện tại (yêu cầu đã đăng nhập)
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Object>> logout(Authentication authentication) {
        authService.logout(authentication.getName());
        return ResponseEntity.ok(ApiResponse.success("Đăng xuất thành công", null));
>>>>>>> 02a60526ee36756cf5a9221bdf2dc09bfeac08d1
    }
}
