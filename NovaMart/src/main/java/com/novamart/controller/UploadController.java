package com.novamart.controller;

import com.novamart.dto.response.ApiResponse;
import com.novamart.service.ImageStorageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/seller/uploads")
@PreAuthorize("hasAuthority('ROLE_SELLER')")
public class UploadController {

    @Autowired
    private ImageStorageService imageStorageService;

    // Seller API: tải một ảnh lên, nhận lại đường dẫn để gắn vào sản phẩm hoặc logo
    @PostMapping
    public ResponseEntity<ApiResponse<Map<String, String>>> upload(@RequestParam("file") MultipartFile file) {
        String url = imageStorageService.store(file);
        return ResponseEntity.ok(ApiResponse.success("Tải ảnh thành công", Map.of("url", url)));
    }
}
