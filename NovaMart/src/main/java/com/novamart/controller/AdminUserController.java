package com.novamart.controller;

import com.novamart.dto.response.ApiResponse;
import com.novamart.service.AuthService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/users")
public class AdminUserController {

    @Autowired
    private AuthService authService;

    /**
     * Admin API: Mở khóa tài khoản bị khóa (do sai mật khẩu nhiều lần hoặc bị khóa thủ công)
     */
    @PatchMapping("/{id}/unlock")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<ApiResponse<String>> unlockAccount(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(authService.unlockAccount(id), null));
    }
}
