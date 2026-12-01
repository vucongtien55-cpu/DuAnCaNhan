package com.novamart.service.impl;

import com.novamart.dto.request.ChangePasswordRequest;
import com.novamart.dto.request.UpdateProfileRequest;
import com.novamart.dto.response.UserResponse;
import com.novamart.entity.User;
import com.novamart.exception.BadRequestException;
import com.novamart.exception.ResourceNotFoundException;
import com.novamart.exception.TooManyRequestsException;
import com.novamart.repository.UserRepository;
import com.novamart.security.JwtTokenProvider;
import com.novamart.security.LoginAttemptService;
import com.novamart.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class UserServiceImpl implements UserService {

    private static final int BCRYPT_MAX_BYTES = 72;
    static final String OWNER_LOCKED_NOTE = "Tài khoản chủ gian hàng bị khóa";

    @Autowired
    private com.novamart.repository.ShopRepository shopRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtTokenProvider tokenProvider;

    @Autowired
    private LoginAttemptService loginAttemptService;

    @Override
    public UserResponse getCurrentUserProfile(String email) {
        // Tìm thông tin người dùng từ email được trích xuất từ JWT
        return mapToResponse(findUser(email));
    }

    @Override
    @Transactional
    public UserResponse updateProfile(String email, UpdateProfileRequest request, String clientIp) {
        User user = findUser(email);

        String phone = StringUtils.hasText(request.getPhone()) ? request.getPhone() : null;
        if (phone != null && phone.startsWith("+84")) {
            phone = "0" + phone.substring(3);
        }
        // Số điện thoại dùng để lấy lại mật khẩu: đổi (hoặc bỏ) số phải xác nhận mật khẩu
        if (!java.util.Objects.equals(phone, user.getPhone())) {
            requireCurrentPassword(user, request.getCurrentPassword(), clientIp);
        }
        // Chỉ kiểm tra trùng khi đổi sang số khác số đang dùng
        if (phone != null && !phone.equals(user.getPhone())
                && userRepository.existsByPhoneIn(List.of(phone, "+84" + phone.substring(1)))) {
            throw new BadRequestException("Số điện thoại này đã được sử dụng trên hệ thống!");
        }

        user.setFullName(request.getFullName().trim());
        user.setPhone(phone);
        return mapToResponse(userRepository.save(user));
    }

    @Override
    @Transactional
    public String changePassword(String email, ChangePasswordRequest request, String clientIp) {
        User user = findUser(email);
        requireCurrentPassword(user, request.getCurrentPassword(), clientIp);
        if (tooLong(request.getNewPassword())) {
            throw new BadRequestException("Mật khẩu quá dài, vui lòng dùng mật khẩu ngắn hơn");
        }
        if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
            throw new BadRequestException("Mật khẩu mới phải khác mật khẩu hiện tại!");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        // Đăng xuất mọi thiết bị khác
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
        loginAttemptService.loginSucceeded(email, clientIp);
        return tokenProvider.generateToken(user.getEmail(), user.getTokenVersion());
    }

    @Override
    public org.springframework.data.domain.Page<UserResponse> searchUsers(
            String keyword, org.springframework.data.domain.Pageable pageable) {
        String text = keyword == null ? "" : keyword.trim();
        return userRepository.findByEmailContainingIgnoreCaseOrFullNameContainingIgnoreCase(text, text, pageable)
                .map(this::mapToResponse);
    }

    @Override
    @Transactional
    public UserResponse setLocked(String adminEmail, Long userId, boolean locked) {
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin tài khoản"));
        // Không khóa quản trị viên (kể cả chính mình), tránh mất quyền quản trị sàn
        if (target.getEmail().equals(adminEmail)
                || target.getRoles().stream().anyMatch(r -> r.getName() == com.novamart.entity.RoleName.ROLE_ADMIN)) {
            throw new BadRequestException("Không thể khóa tài khoản quản trị viên!");
        }
        target.setStatus(locked ? "LOCKED" : "ACTIVE");
        // Token cũ không được sống lại khi mở khóa
        target.setTokenVersion(target.getTokenVersion() + 1);
        syncShopWithOwner(userId, locked);
        return mapToResponse(userRepository.save(target));
    }

    // Khóa người bán thì gian hàng ngừng bán theo. Mở khóa chỉ mở lại shop đã bị khóa vì lý do này,
    // không đụng tới shop Admin khóa riêng
    private void syncShopWithOwner(Long ownerId, boolean locked) {
        shopRepository.findByOwnerId(ownerId).ifPresent(shop -> {
            if (locked && "ACTIVE".equals(shop.getStatus())) {
                shop.setStatus("SUSPENDED");
                shop.setAdminNote(OWNER_LOCKED_NOTE);
                shopRepository.save(shop);
            } else if (!locked && "SUSPENDED".equals(shop.getStatus()) && OWNER_LOCKED_NOTE.equals(shop.getAdminNote())) {
                shop.setStatus("ACTIVE");
                shop.setAdminNote(null);
                shopRepository.save(shop);
            }
        });
    }

    private void requireCurrentPassword(User user, String password, String clientIp) {
        // Chặn dò mật khẩu hiện tại bằng một token bị lấy cắp
        if (loginAttemptService.isBlocked(user.getEmail(), clientIp)) {
            throw new TooManyRequestsException("Bạn đã đăng nhập sai quá nhiều lần. Vui lòng thử lại sau ít phút!");
        }
        if (!StringUtils.hasText(password)) {
            throw new BadRequestException("Vui lòng nhập mật khẩu hiện tại để đổi số điện thoại!");
        }
        if (tooLong(password) || !passwordEncoder.matches(password, user.getPassword())) {
            loginAttemptService.loginFailed(user.getEmail(), clientIp);
            // 400 chứ không phải 401: phiên đăng nhập vẫn hợp lệ
            throw new BadRequestException("Mật khẩu hiện tại không đúng!");
        }
    }

    private boolean tooLong(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES;
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thông tin tài khoản"));
    }

    private UserResponse mapToResponse(User user) {
        return UserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .phone(user.getPhone())
                .avatarUrl(user.getAvatarUrl())
                .status(user.getStatus())
                .roles(user.getRoles().stream().map(r -> r.getName().name()).collect(Collectors.toSet()))
                .build();
    }
}
