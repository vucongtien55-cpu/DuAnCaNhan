package com.novamart.controller;

import com.novamart.dto.response.ApiResponse;
import com.novamart.exception.ResourceNotFoundException;
import com.novamart.repository.NotificationRepository;
import com.novamart.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private UserRepository userRepository;

    private Long userId(Authentication authentication) {
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"))
                .getId();
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Map<String, Object>>> list(Authentication authentication) {
        Long id = userId(authentication);
        List<Map<String, Object>> items = notificationRepository.findTop30ByUserIdOrderByIdDesc(id).stream()
                .map(n -> Map.<String, Object>of(
                        "id", n.getId(),
                        "message", n.getMessage(),
                        "link", n.getLink() == null ? "" : n.getLink(),
                        "read", n.isRead(),
                        "createdAt", n.getCreatedAt()))
                .toList();
        return ResponseEntity.ok(ApiResponse.success(Map.of(
                "unread", notificationRepository.countByUserIdAndReadFalse(id), "items", items)));
    }

    @PatchMapping("/read-all")
    @Transactional
    public ResponseEntity<ApiResponse<Void>> readAll(Authentication authentication) {
        notificationRepository.markAllRead(userId(authentication));
        return ResponseEntity.ok(ApiResponse.success("Đã đánh dấu đã đọc", null));
    }
}
