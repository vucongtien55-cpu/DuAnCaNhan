package com.novamart.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * Gửi email hệ thống. Chạy bất đồng bộ để thời gian phản hồi API không phụ thuộc vào SMTP
 * (tránh lộ email nào tồn tại qua độ trễ). Nếu chưa cấu hình SMTP thì ghi link vào log để dev kiểm thử.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    @Autowired
    private ObjectProvider<JavaMailSender> mailSenderProvider;

    @Value("${app.mail.from:}")
    private String from;

    @Value("${spring.mail.username:}")
    private String smtpUsername;

    @Async
    public void sendPasswordResetEmail(String to, String fullName, String resetLink, int validMinutes) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) {
            log.warn("Chưa cấu hình SMTP (SPRING_MAIL_HOST) - không gửi được email. [DEV] Link đặt lại mật khẩu cho {}: {}",
                    to, resetLink);
            return;
        }
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            String sender_from = !from.isBlank() ? from : smtpUsername;
            if (!sender_from.isBlank()) {
                msg.setFrom(sender_from);
            }
            msg.setTo(to);
            msg.setSubject("NovaMart - Đặt lại mật khẩu");
            msg.setText("Xin chào " + fullName + ",\n\n"
                    + "Chúng tôi nhận được yêu cầu đặt lại mật khẩu cho tài khoản NovaMart của bạn.\n"
                    + "Nhấn vào liên kết bên dưới để đặt mật khẩu mới (có hiệu lực trong " + validMinutes + " phút):\n\n"
                    + resetLink + "\n\n"
                    + "Nếu bạn không yêu cầu, hãy bỏ qua email này - mật khẩu của bạn vẫn được giữ nguyên.\n\n"
                    + "NovaMart");
            sender.send(msg);
            log.info("Đã gửi email đặt lại mật khẩu tới {}", to);
        } catch (Exception e) {
            log.error("Gửi email đặt lại mật khẩu tới {} thất bại: {}", to, e.getMessage());
        }
    }
}
