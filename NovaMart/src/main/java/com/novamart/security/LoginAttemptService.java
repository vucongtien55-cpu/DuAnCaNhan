package com.novamart.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Đếm số lần đăng nhập sai theo email và theo IP để chống dò mật khẩu (brute-force).
 * Lưu trong bộ nhớ: reset khi khởi động lại và chỉ đúng khi chạy 1 instance.
 */
@Component
public class LoginAttemptService {

    // Giới hạn kích thước map, vượt quá thì dọn các bản ghi đã hết hạn
    private static final int CLEANUP_THRESHOLD = 10_000;

    @Value("${app.login.max-attempts-per-email:5}")
    private int maxAttemptsPerEmail;

    @Value("${app.login.max-attempts-per-ip:20}")
    private int maxAttemptsPerIp;

    // Ngưỡng cao hơn cho một email trên mọi IP, chặn kiểu dò mật khẩu phân tán
    @Value("${app.login.max-attempts-per-email-all-ips:50}")
    private int maxAttemptsPerEmailAllIps;

    @Value("${app.login.lock-minutes:15}")
    private long lockMinutes;

    private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

    // Giới hạn chặt tính theo cặp email + IP, để người khác nhập sai không khóa được chủ tài khoản
    public boolean isBlocked(String email, String ip) {
        return isOverLimit(pairKey(email, ip), maxAttemptsPerEmail)
                || isOverLimit("ip:" + ip, maxAttemptsPerIp)
                || isOverLimit("email:" + email, maxAttemptsPerEmailAllIps);
    }

    // Ghi nhận một lần đăng nhập sai
    public void loginFailed(String email, String ip) {
        increase(pairKey(email, ip));
        increase("email:" + email);
        increase("ip:" + ip);
        if (attempts.size() > CLEANUP_THRESHOLD) {
            attempts.entrySet().removeIf(e -> isExpired(e.getValue()));
        }
    }

    // Đăng nhập thành công chỉ xóa bộ đếm của chính cặp email + IP này (các bộ đếm khác giữ nguyên)
    public void loginSucceeded(String email, String ip) {
        attempts.remove(pairKey(email, ip));
    }

    // Chủ tài khoản đã đặt lại mật khẩu: gỡ mọi giới hạn gắn với email
    public void unlock(String email) {
        attempts.remove("email:" + email);
        attempts.keySet().removeIf(key -> key.startsWith("pair:" + email + "|"));
    }

    private String pairKey(String email, String ip) {
        return "pair:" + email + "|" + ip;
    }

    private boolean isOverLimit(String key, int limit) {
        Attempt attempt = attempts.get(key);
        if (attempt == null) return false;
        if (isExpired(attempt)) {
            attempts.remove(key, attempt);
            return false;
        }
        return attempt.count >= limit;
    }

    private void increase(String key) {
        attempts.compute(key, (k, old) -> {
            if (old == null || isExpired(old)) {
                return new Attempt(1, Instant.now());
            }
            return new Attempt(old.count + 1, Instant.now());
        });
    }

    // Bộ đếm hết hạn sau lockMinutes kể từ lần sai gần nhất
    private boolean isExpired(Attempt attempt) {
        return attempt.lastFailure.plus(Duration.ofMinutes(lockMinutes)).isBefore(Instant.now());
    }

    private record Attempt(int count, Instant lastFailure) {
    }
}
