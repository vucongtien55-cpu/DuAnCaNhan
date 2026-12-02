package com.novamart.controller;

import com.novamart.dto.request.SaveBankAccountRequest;
import com.novamart.dto.response.ApiResponse;
import com.novamart.dto.response.BankAccountResponse;
import com.novamart.dto.response.BankQrPreviewResponse;
import com.novamart.service.BankAccountService;
import com.novamart.service.vietqr.BankDirectory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
public class BankAccountController {

    @Autowired private BankAccountService bankAccountService;
    @Autowired private BankDirectory bankDirectory;

    @GetMapping("/seller/banks")
    @PreAuthorize("hasAuthority('ROLE_SELLER')")
    public ResponseEntity<ApiResponse<List<BankDirectory.Bank>>> banks() {
        return ResponseEntity.ok(ApiResponse.success(bankDirectory.all()));
    }

    @GetMapping("/seller/bank-account")
    @PreAuthorize("hasAuthority('ROLE_SELLER')")
    public ResponseEntity<ApiResponse<BankAccountResponse>> mine(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(bankAccountService.getMine(authentication.getName())));
    }

    @PostMapping("/seller/bank-account/qr")
    @PreAuthorize("hasAuthority('ROLE_SELLER')")
    public ResponseEntity<ApiResponse<BankQrPreviewResponse>> readQr(Authentication authentication,
                                                                     @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(ApiResponse.success(bankAccountService.readQr(authentication.getName(), file)));
    }

    @PutMapping("/seller/bank-account")
    @PreAuthorize("hasAuthority('ROLE_SELLER')")
    public ResponseEntity<ApiResponse<BankAccountResponse>> save(Authentication authentication,
                                                                 @Valid @RequestBody SaveBankAccountRequest request,
                                                                 HttpServletRequest http) {
        return ResponseEntity.ok(ApiResponse.success("Đã lưu tài khoản nhận tiền",
                bankAccountService.save(authentication.getName(), request, http.getRemoteAddr())));
    }

    // POST thay vì DELETE để mật khẩu nằm trong thân yêu cầu, không nằm trên địa chỉ
    @PostMapping("/seller/bank-account/remove")
    @PreAuthorize("hasAuthority('ROLE_SELLER')")
    public ResponseEntity<ApiResponse<BankAccountResponse>> remove(Authentication authentication,
                                                                   @RequestBody Map<String, String> body,
                                                                   HttpServletRequest http) {
        return ResponseEntity.ok(ApiResponse.success("Đã xóa tài khoản nhận tiền",
                bankAccountService.remove(authentication.getName(), body.get("password"), http.getRemoteAddr())));
    }

    @PostMapping("/seller/bank-account/submit")
    @PreAuthorize("hasAuthority('ROLE_SELLER')")
    public ResponseEntity<ApiResponse<BankAccountResponse>> submit(Authentication authentication, HttpServletRequest http) {
        return ResponseEntity.ok(ApiResponse.success("Đã gửi yêu cầu xác minh",
                bankAccountService.submit(authentication.getName(), http.getRemoteAddr())));
    }

    @GetMapping("/admin/bank-accounts")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<ApiResponse<List<BankAccountResponse>>> list(@RequestParam(defaultValue = "PENDING") String status) {
        return ResponseEntity.ok(ApiResponse.success(bankAccountService.listByStatus(status)));
    }

    @PatchMapping("/admin/bank-accounts/{shopId}/approve")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<ApiResponse<BankAccountResponse>> approve(Authentication authentication,
                                                                    @PathVariable Long shopId, HttpServletRequest http) {
        return ResponseEntity.ok(ApiResponse.success("Đã xác minh tài khoản",
                bankAccountService.approve(authentication.getName(), shopId, http.getRemoteAddr())));
    }

    @PatchMapping("/admin/bank-accounts/{shopId}/reject")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<ApiResponse<BankAccountResponse>> reject(Authentication authentication, @PathVariable Long shopId,
                                                                   @RequestParam String reason, HttpServletRequest http) {
        return ResponseEntity.ok(ApiResponse.success("Đã từ chối tài khoản",
                bankAccountService.reject(authentication.getName(), shopId, reason, http.getRemoteAddr())));
    }

    @PatchMapping("/admin/bank-accounts/{shopId}/revoke")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ResponseEntity<ApiResponse<BankAccountResponse>> revoke(Authentication authentication, @PathVariable Long shopId,
                                                                   @RequestParam String reason, HttpServletRequest http) {
        return ResponseEntity.ok(ApiResponse.success("Đã vô hiệu tài khoản",
                bankAccountService.revoke(authentication.getName(), shopId, reason, http.getRemoteAddr())));
    }
}
