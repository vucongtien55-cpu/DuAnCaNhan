package com.novamart.service;

import com.novamart.dto.request.ResetChannel;
import com.novamart.entity.RegistrationCode;
import com.novamart.entity.User;
import com.novamart.exception.BadRequestException;
import com.novamart.exception.TooManyRequestsException;
import com.novamart.repository.RegistrationCodeRepository;
import com.novamart.repository.UserRepository;
import com.novamart.security.ResetCodeSender;
import com.novamart.security.ResetRequestLimiter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * Xác minh tài khoản mới bằng mã 6 số. Chỉ áp dụng khi bật app.registration.require-verification.
 */
@Service
public class RegistrationVerificationService {

    private static final int CODE_TTL_MINUTES = 10;
    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final String INVALID_CODE =
            "Mã xác minh không đúng hoặc đã hết hạn. Vui lòng kiểm tra lại hoặc yêu cầu mã mới.";

    private final SecureRandom random = new SecureRandom();

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RegistrationCodeRepository codeRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ResetCodeSender codeSender;

    @Autowired
    private ResetRequestLimiter requestLimiter;

    @Value("${app.registration.require-verification:false}")
    private boolean required;

    public boolean isRequired() {
        return required;
    }

    // Tạo và gửi mã cho một tài khoản chưa xác minh. Trả về mã để controller hiện ở chế độ demo
    @Transactional
    public String issueCode(String email, String clientIp) {
        User user = findUnverified(email);
        if (!requestLimiter.tryAcquire("VERIFY:" + user.getEmail(), clientIp)) {
            throw new TooManyRequestsException("Bạn yêu cầu mã quá nhanh hoặc quá nhiều lần. Vui lòng thử lại sau!");
        }
        String code = String.format("%06d", random.nextInt(1_000_000));
        RegistrationCode record = codeRepository.findByUserIdWithLock(user.getId())
                .orElseGet(() -> RegistrationCode.builder().user(user).build());
        record.setCodeHash(passwordEncoder.encode(code));
        record.setExpiresAt(LocalDateTime.now().plusMinutes(CODE_TTL_MINUTES));
        record.setFailedAttempts(0);
        codeRepository.save(record);
        codeSender.send(ResetChannel.EMAIL, user.getEmail(), code, ResetCodeSender.Purpose.REGISTRATION);
        return code;
    }

    // noRollbackFor: số lần nhập sai phải được lưu lại dù request báo lỗi
    @Transactional(noRollbackFor = BadRequestException.class)
    public void verify(String email, String code) {
        User user = findUnverified(email);
        RegistrationCode record = codeRepository.findByUserIdWithLock(user.getId())
                .orElseThrow(() -> new BadRequestException(INVALID_CODE));
        if (record.getExpiresAt().isBefore(LocalDateTime.now()) || record.getFailedAttempts() >= MAX_FAILED_ATTEMPTS) {
            throw new BadRequestException(INVALID_CODE);
        }
        if (!passwordEncoder.matches(code, record.getCodeHash())) {
            record.setFailedAttempts(record.getFailedAttempts() + 1);
            codeRepository.save(record);
            throw new BadRequestException(INVALID_CODE);
        }
        user.setEmailVerified(true);
        userRepository.save(user);
        codeRepository.delete(record);
    }

    private User findUnverified(String email) {
        return userRepository.findByEmail(email == null ? "" : email.toLowerCase(Locale.ROOT).trim())
                .filter(user -> !user.isEmailVerified())
                .orElseThrow(() -> new BadRequestException("Tài khoản không tồn tại hoặc đã được xác minh!"));
    }
}
