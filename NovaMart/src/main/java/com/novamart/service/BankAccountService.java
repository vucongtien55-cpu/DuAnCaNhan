package com.novamart.service;

import com.novamart.dto.request.SaveBankAccountRequest;
import com.novamart.dto.response.BankAccountResponse;
import com.novamart.dto.response.BankQrPreviewResponse;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface BankAccountService {

    // Đọc ảnh QR của người bán, chỉ trả kết quả để xem lại
    BankQrPreviewResponse readQr(String sellerEmail, MultipartFile file);

    BankAccountResponse getMine(String sellerEmail);

    BankAccountResponse save(String sellerEmail, SaveBankAccountRequest request, String clientIp);

    BankAccountResponse remove(String sellerEmail, String password, String clientIp);

    // Người bán báo đã chuyển khoản xác minh: chuyển sang chờ Admin duyệt
    BankAccountResponse submit(String sellerEmail, String clientIp);

    // Admin
    List<BankAccountResponse> listByStatus(String status);

    BankAccountResponse approve(String adminEmail, Long shopId, String clientIp);

    BankAccountResponse reject(String adminEmail, Long shopId, String reason, String clientIp);

    // Vô hiệu tài khoản đã xác minh (ví dụ bị lộ): QR của các đơn chưa trả tiền cũng bị ẩn
    BankAccountResponse revoke(String adminEmail, Long shopId, String reason, String clientIp);
}
