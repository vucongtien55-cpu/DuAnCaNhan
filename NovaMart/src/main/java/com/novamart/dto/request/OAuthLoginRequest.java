package com.novamart.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * Client chỉ gửi token do Google/Facebook cấp. Email, tên, ID người dùng
 * do server tự xác minh với nhà cung cấp, không tin dữ liệu từ client.
 */
@Data
public class OAuthLoginRequest {

    @NotBlank(message = "Provider không được để trống (google / facebook)")
    private String provider; // "google" hoặc "facebook"

    // Google: id_token (credential). Facebook: access_token
    @NotBlank(message = "Token không được để trống")
    private String token;
}
