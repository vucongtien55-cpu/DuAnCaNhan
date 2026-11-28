package com.novamart.security;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Giới hạn số lần yêu cầu mã đặt lại mật khẩu, tránh spam và dò mã bằng cách xin mã mới liên tục.
 * Lưu trong bộ nhớ: reset khi khởi động lại và chỉ đúng khi chạy 1 instance.
 */
@Component
public class ResetRequestLimiter {

    private static final Duration COOLDOWN = Duration.ofSeconds(60);
    private static final Duration WINDOW = Duration.ofHours(1);
    private static final int MAX_PER_IDENTIFIER = 5;
    private static final int MAX_PER_IP = 20;
    private static final int CLEANUP_THRESHOLD = 10_000;

    private final Map<String, Deque<Instant>> requests = new HashMap<>();

    public synchronized boolean tryAcquire(String identifier, String ip) {
        Instant now = Instant.now();
        if (requests.size() > CLEANUP_THRESHOLD) {
            requests.values().removeIf(times -> times.peekLast().isBefore(now.minus(WINDOW)));
        }

        Deque<Instant> byId = recent("id:" + identifier, now);
        Deque<Instant> byIp = recent("ip:" + ip, now);
        boolean coolingDown = !byId.isEmpty() && byId.peekLast().isAfter(now.minus(COOLDOWN));
        if (coolingDown || byId.size() >= MAX_PER_IDENTIFIER || byIp.size() >= MAX_PER_IP) {
            return false;
        }

        byId.addLast(now);
        byIp.addLast(now);
        requests.put("id:" + identifier, byId);
        requests.put("ip:" + ip, byIp);
        return true;
    }

    private Deque<Instant> recent(String key, Instant now) {
        Deque<Instant> times = requests.getOrDefault(key, new ArrayDeque<>());
        while (!times.isEmpty() && times.peekFirst().isBefore(now.minus(WINDOW))) {
            times.removeFirst();
        }
        return times;
    }
}
