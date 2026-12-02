package com.novamart.security;

import com.novamart.dto.request.ResetChannel;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Gửi mã đặt lại mật khẩu tới người dùng.
 * - EMAIL: gửi qua SMTP khi đã cấu hình spring.mail.host.
 * - PHONE (chưa tích hợp SMS) hoặc chưa cấu hình SMTP: chỉ in mã ra console khi bật cờ phát triển.
 */
@Slf4j
@Component
public class ResetCodeSender {

    private final JavaMailSender mailSender; // null khi chưa cấu hình SMTP
    private final String from;
    private final boolean logCode;

    // Gửi ở luồng riêng: SMTP chậm không giữ request, và thời gian phản hồi không để lộ email nào có tài khoản
    private final ExecutorService mailExecutor = Executors.newSingleThreadExecutor();

    public ResetCodeSender(ObjectProvider<JavaMailSender> mailSender,
                           @Value("${app.mail.from:}") String from,
                           @Value("${app.password-reset.log-code:false}") boolean logCode) {
        this.mailSender = mailSender.getIfAvailable();
        this.from = from;
        this.logCode = logCode;
    }

    // Mục đích của mã, dùng cho tiêu đề và nội dung
    public enum Purpose {
        PASSWORD_RESET("đặt lại mật khẩu"),
        REGISTRATION("xác minh tài khoản");

        private final String text;

        Purpose(String text) {
            this.text = text;
        }
    }

    public void send(ResetChannel channel, String destination, String code) {
        send(channel, destination, code, Purpose.PASSWORD_RESET);
    }

    public void send(ResetChannel channel, String destination, String code, Purpose purpose) {
        if (channel == ResetChannel.EMAIL && mailSender != null) {
            mailExecutor.execute(() -> sendEmail(destination, code, purpose));
        } else if (logCode) {
            log.warn("[CHỈ DÙNG KHI PHÁT TRIỂN] Mã {} qua {} cho {}: {}", purpose.text, channel, destination, code);
        } else {
            log.warn("Chưa cấu hình dịch vụ gửi {}, không gửi được mã {}", channel, purpose.text);
        }
    }

    private void sendEmail(String destination, String code, Purpose purpose) {
        SimpleMailMessage message = new SimpleMailMessage();
        if (!from.isBlank()) {
            message.setFrom(from);
        }
        message.setTo(destination);
        message.setSubject("NovaMart - Mã " + purpose.text);
        message.setText("""
                Chào bạn,

                Mã %s NovaMart của bạn là: %s

                Mã có hiệu lực trong 10 phút. Không chia sẻ mã này cho bất kỳ ai.
                Nếu bạn không yêu cầu, hãy bỏ qua email này.
                """.formatted(purpose.text, code));
        try {
            mailSender.send(message);
            log.info("Đã gửi email mã {}", purpose.text);
        } catch (MailException e) {
            // Không ghi mã ra log; chỉ ghi nguyên nhân để sửa cấu hình
            log.error("Gửi email mã {} thất bại: {}", purpose.text, e.getMessage());
        }
    }

    @PreDestroy
    void shutdown() {
        mailExecutor.shutdown();
    }
}
