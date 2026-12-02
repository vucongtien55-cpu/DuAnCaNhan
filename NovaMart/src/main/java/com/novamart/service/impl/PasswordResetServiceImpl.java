package com.novamart.service.impl;

import com.novamart.dto.request.ForgotPasswordRequest;
import com.novamart.dto.request.ResetChannel;
import com.novamart.dto.request.ResetPasswordRequest;
import com.novamart.dto.request.VerifyResetCodeRequest;
import com.novamart.entity.PasswordResetCode;
import com.novamart.entity.RoleName;
import com.novamart.entity.User;
import com.novamart.exception.BadRequestException;
import com.novamart.exception.TooManyRequestsException;
import com.novamart.repository.PasswordResetCodeRepository;
import com.novamart.repository.UserRepository;
import com.novamart.security.LoginAttemptService;
import com.novamart.security.ResetCodeSender;
import com.novamart.security.ResetRequestLimiter;
import com.novamart.service.PasswordResetService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class PasswordResetServiceImpl implements PasswordResetService {

    private static final int CODE_TTL_MINUTES = 10;
    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final int BCRYPT_MAX_BYTES = 72;
    // Một thông báo chung cho mọi trường hợp sai để không lộ tài khoản nào tồn tại
    private static final String INVALID_CODE =
            "Mã xác minh không đúng hoặc đã hết hạn. Vui lòng kiểm tra lại hoặc yêu cầu mã mới.";

    private final SecureRandom random = new SecureRandom();

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordResetCodeRepository codeRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ResetCodeSender codeSender;

    @Autowired
    private ResetRequestLimiter requestLimiter;

    @Autowired
    private LoginAttemptService loginAttemptService;

    @Override
    @Transactional
    public String requestCode(ForgotPasswordRequest request, String clientIp) {
        String identifier = normalize(request.getChannel(), request.getIdentifier());

        // Giới hạn áp dụng cho mọi giá trị nhập vào, kể cả không tồn tại, để hạn chế việc dò tài khoản
        if (!requestLimiter.tryAcquire(request.getChannel() + ":" + identifier, clientIp)) {
            throw new TooManyRequestsException("Bạn yêu cầu mã quá nhanh hoặc quá nhiều lần. Vui lòng thử lại sau!");
        }

        User user = requireUserForReset(request.getChannel(), identifier);

        String code = String.format("%06d", random.nextInt(1_000_000));
        PasswordResetCode resetCode = codeRepository.findByUserIdWithLock(user.getId())
                .orElseGet(() -> PasswordResetCode.builder().user(user).build());
        resetCode.setCodeHash(passwordEncoder.encode(code));
        resetCode.setExpiresAt(LocalDateTime.now().plusMinutes(CODE_TTL_MINUTES));
        resetCode.setFailedAttempts(0);
        codeRepository.save(resetCode);

        String destination = request.getChannel() == ResetChannel.EMAIL ? user.getEmail() : user.getPhone();
        codeSender.send(request.getChannel(), destination, code);
        return code;
    }

    // noRollbackFor: số lần nhập sai phải được lưu lại dù request báo lỗi
    @Override
    @Transactional(noRollbackFor = BadRequestException.class)
    public void verifyCode(VerifyResetCodeRequest request) {
        checkCode(request);
    }

    @Override
    @Transactional(noRollbackFor = BadRequestException.class)
    public void resetPassword(ResetPasswordRequest request) {
        if (request.getNewPassword().getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw new BadRequestException("Mật khẩu quá dài, vui lòng dùng mật khẩu ngắn hơn");
        }

        PasswordResetCode resetCode = checkCode(request);
        User user = resetCode.getUser();
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        // Thu hồi mọi token đã cấp trước đó
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
        codeRepository.delete(resetCode);
        loginAttemptService.unlock(user.getEmail());
    }

    private PasswordResetCode checkCode(VerifyResetCodeRequest request) {
        String identifier = normalize(request.getChannel(), request.getIdentifier());

        PasswordResetCode resetCode = findUser(request.getChannel(), identifier)
                .flatMap(user -> codeRepository.findByUserIdWithLock(user.getId()))
                .orElseThrow(() -> new BadRequestException(INVALID_CODE));

        if (resetCode.getExpiresAt().isBefore(LocalDateTime.now())
                || resetCode.getFailedAttempts() >= MAX_FAILED_ATTEMPTS) {
            throw new BadRequestException(INVALID_CODE);
        }

        if (!passwordEncoder.matches(request.getCode(), resetCode.getCodeHash())) {
            resetCode.setFailedAttempts(resetCode.getFailedAttempts() + 1);
            codeRepository.save(resetCode);
            throw new BadRequestException(INVALID_CODE);
        }
        return resetCode;
    }

    private String normalize(ResetChannel channel, String identifier) {
        if (channel == ResetChannel.EMAIL) {
            return identifier.toLowerCase(Locale.ROOT).trim();
        }
        // "+84 912-345-678" -> "0912345678"
        String phone = identifier.replaceAll("[\\s.-]", "");
        return phone.startsWith("+84") ? "0" + phone.substring(3) : phone;
    }

    // Bước xin mã: báo rõ lý do khi không thể gửi mã
    private User requireUserForReset(ResetChannel channel, String identifier) {
        List<User> accounts = findAccounts(channel, identifier);
        if (accounts.isEmpty()) {
            throw new BadRequestException((channel == ResetChannel.EMAIL ? "Email" : "Số điện thoại")
                    + " chưa được đăng ký tài khoản!");
        }
        // Số điện thoại không bắt buộc duy nhất: trùng nhiều tài khoản thì không xác định được chủ.
        // Số chưa được xác minh nên tài khoản Admin chỉ được đặt lại qua email.
        if (channel == ResetChannel.PHONE && (accounts.size() > 1 || isAdmin(accounts.get(0)))) {
            throw new BadRequestException("Số điện thoại này không dùng để xác minh được, vui lòng dùng email.");
        }
        if (isLocked(accounts.get(0))) {
            throw new BadRequestException("Tài khoản đang bị khóa! Vui lòng liên hệ quản trị viên.");
        }
        return accounts.get(0);
    }

    // Bước kiểm tra mã: cùng điều kiện như trên, nhưng chỉ trả về rỗng
    private Optional<User> findUser(ResetChannel channel, String identifier) {
        List<User> accounts = findAccounts(channel, identifier);
        if (accounts.size() != 1 || isLocked(accounts.get(0))
                || (channel == ResetChannel.PHONE && isAdmin(accounts.get(0)))) {
            return Optional.empty();
        }
        return Optional.of(accounts.get(0));
    }

    private List<User> findAccounts(ResetChannel channel, String identifier) {
        if (channel == ResetChannel.EMAIL) {
            return userRepository.findByEmail(identifier).stream().toList();
        }
        if (!identifier.matches("^0\\d{9,10}$")) {
            return List.of();
        }
        return userRepository.findByPhoneIn(List.of(identifier, "+84" + identifier.substring(1)));
    }

    private boolean isAdmin(User user) {
        return user.getRoles().stream().anyMatch(r -> r.getName() == RoleName.ROLE_ADMIN);
    }

    private boolean isLocked(User user) {
        return "LOCKED".equalsIgnoreCase(user.getStatus());
    }
}
