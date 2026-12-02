package com.novamart.service.impl;

import com.novamart.dto.request.ForgotPasswordRequest;
import com.novamart.dto.request.LoginRequest;
import com.novamart.dto.request.OAuthLoginRequest;
import com.novamart.dto.request.RegisterRequest;
import com.novamart.dto.request.ResetPasswordRequest;
import com.novamart.dto.response.AuthResponse;
import com.novamart.entity.Role;
import com.novamart.entity.RoleName;
import com.novamart.entity.User;
import com.novamart.exception.BadRequestException;
import com.novamart.repository.RoleRepository;
import com.novamart.repository.UserRepository;
import com.novamart.security.JwtTokenProvider;
import com.novamart.security.OAuthTokenVerifier;
import com.novamart.service.AuthService;
import com.novamart.service.EmailService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AuthServiceImpl implements AuthService {

        @Autowired
        private UserRepository userRepository;

        @Autowired
        private RoleRepository roleRepository;

        @Autowired
        private PasswordEncoder passwordEncoder;

        @Autowired
        private AuthenticationManager authenticationManager;

        @Autowired
        private JwtTokenProvider tokenProvider;

        @Autowired
        private OAuthTokenVerifier oauthTokenVerifier;

        @Autowired
        private EmailService emailService;

        @Value("${app.base-url:http://localhost:8082}")
        private String appBaseUrl;

        @Override
        @Transactional
        public String register(RegisterRequest request) {
                // Chuẩn hóa email về dạng chữ thường và loại bỏ khoảng trắng thừa
                String emailClean = request.getEmail().toLowerCase().trim();

                // Kiểm tra xem email đã được đăng ký trước đó chưa
                if (userRepository.existsByEmail(emailClean)) {
                        throw new BadRequestException("Email này đã được sử dụng trên hệ thống!");
                }

                // Tìm vai trò mặc định Khách hàng (ROLE_CUSTOMER), nếu chưa có trong DB thì tự
                // khởi tạo
                Role customerRole = roleRepository.findByName(RoleName.ROLE_CUSTOMER)
                                .orElseGet(() -> roleRepository.save(Role.builder()
                                                .name(RoleName.ROLE_CUSTOMER)
                                                .displayName("Khách hàng")
                                                .description("Tài khoản khách mua hàng")
                                                .build()));

                Set<Role> roles = new HashSet<>();
                roles.add(customerRole);

                // Mã hóa mật khẩu bằng BCrypt trước khi lưu vào database
                User user = User.builder()
                                .email(emailClean)
                                .password(passwordEncoder.encode(request.getPassword()))
                                .fullName(request.getFullName())
                                .phone(request.getPhone())
                                .status("ACTIVE")
                                .roles(roles)
                                .build();

                userRepository.save(user);
                return "Đăng ký tài khoản thành công!";
        }

        // Ghi nhận một lần đăng nhập sai; khóa tài khoản khi đạt ngưỡng
        private void recordFailedLogin(String email) {
                userRepository.findByEmail(email).ifPresent(u -> {
                        // Tài khoản đã bị khóa thì không đếm thêm
                        if ("LOCKED".equalsIgnoreCase(u.getStatus())) {
                                return;
                        }
                        int attempts = u.getFailedLoginAttempts() + 1;
                        u.setFailedLoginAttempts(attempts);
                        if (attempts >= MAX_FAILED_ATTEMPTS) {
                                u.setStatus("LOCKED");
                                u.setLockedAt(LocalDateTime.now());
                                log.warn("Tài khoản {} bị khóa sau {} lần đăng nhập sai", email, attempts);
                        }
                        userRepository.save(u);
                });
        }

        @Override
        public AuthResponse login(LoginRequest request) {
                String emailClean = request.getEmail().toLowerCase().trim();

                // Thực hiện xác thực người dùng qua Spring Security AuthenticationManager
                Authentication authentication;
                try {
                        authentication = authenticationManager.authenticate(
                                        new UsernamePasswordAuthenticationToken(emailClean, request.getPassword()));
                } catch (BadCredentialsException ex) {
                        // Sai mật khẩu: tăng bộ đếm, đủ số lần thì khóa tài khoản
                        recordFailedLogin(emailClean);
                        throw ex;
                }

                // Đăng nhập thành công: xóa bộ đếm lần sai
                User user = userRepository.findByEmail(emailClean)
                                .orElseThrow(() -> new BadRequestException("Không tìm thấy thông tin tài khoản"));
                if (user.getFailedLoginAttempts() != 0 || user.getLockedAt() != null) {
                        user.setFailedLoginAttempts(0);
                        user.setLockedAt(null);
                        userRepository.save(user);
                }

                // Tạo JWT Access Token dựa trên email
                String token = tokenProvider.generateToken(authentication.getName());

                Set<String> roles = user.getRoles().stream()
                                .map(r -> r.getName().name())
                                .collect(Collectors.toSet());

                return AuthResponse.builder()
                                .accessToken(token)
                                .tokenType("Bearer")
                                .email(user.getEmail())
                                .fullName(user.getFullName())
                                .roles(roles)
                                .build();
        }

        private static final Logger log = LoggerFactory.getLogger(AuthServiceImpl.class);
        private static final int RESET_TOKEN_MINUTES = 30;
        private static final int MAX_FAILED_ATTEMPTS = 5;
        private static final String FORGOT_MESSAGE = "Nếu email tồn tại trong hệ thống, hướng dẫn đặt lại mật khẩu đã được gửi. Vui lòng kiểm tra email của bạn!";

        // Băm token bằng SHA-256 để không lưu token gốc trong database
        private static String hashToken(String token) {
                try {
                        byte[] digest = MessageDigest.getInstance("SHA-256")
                                        .digest(token.getBytes(StandardCharsets.UTF_8));
                        return HexFormat.of().formatHex(digest);
                } catch (NoSuchAlgorithmException e) {
                        throw new IllegalStateException(e);
                }
        }

        @Override
        @Transactional
        public String forgotPassword(ForgotPasswordRequest request) {
                String emailClean = request.getEmail().toLowerCase().trim();

                // Luôn trả cùng một thông báo để không lộ email nào đã đăng ký
                userRepository.findByEmail(emailClean).ifPresent(user -> {
                        String rawToken = UUID.randomUUID().toString();
                        user.setPasswordResetToken(hashToken(rawToken));
                        user.setPasswordResetTokenExpiry(LocalDateTime.now().plusMinutes(RESET_TOKEN_MINUTES));
                        userRepository.save(user);

                        String link = appBaseUrl.replaceAll("/+$", "") + "/reset-password.html?token=" + rawToken;
                        emailService.sendPasswordResetEmail(user.getEmail(), user.getFullName(), link,
                                        RESET_TOKEN_MINUTES);
                });
                return FORGOT_MESSAGE;
        }

        @Override
        @Transactional
        public String resetPassword(ResetPasswordRequest request) {
                if (!request.getNewPassword().equals(request.getConfirmPassword())) {
                        throw new BadRequestException("Mật khẩu xác nhận không khớp!");
                }

                User user = userRepository.findByPasswordResetToken(hashToken(request.getToken().trim()))
                                .orElseThrow(() -> new BadRequestException("Token không hợp lệ hoặc đã hết hạn!"));

                if (user.getPasswordResetTokenExpiry() == null
                                || user.getPasswordResetTokenExpiry().isBefore(LocalDateTime.now())) {
                        user.setPasswordResetToken(null);
                        user.setPasswordResetTokenExpiry(null);
                        userRepository.save(user);
                        throw new BadRequestException("Token không hợp lệ hoặc đã hết hạn!");
                }

                user.setPassword(passwordEncoder.encode(request.getNewPassword()));
                // Token chỉ dùng được một lần
                user.setPasswordResetToken(null);
                user.setPasswordResetTokenExpiry(null);
                userRepository.save(user);

                return "Đặt lại mật khẩu mới thành công!";
        }

        @Override
        @Transactional
        public String unlockAccount(Long userId) {
                User user = userRepository.findById(userId)
                                .orElseThrow(() -> new BadRequestException(
                                                "Không tìm thấy người dùng với ID: " + userId));

                // Mở khóa tài khoản bằng cách chuyển trạng thái về ACTIVE
                user.setStatus("ACTIVE");
                user.setFailedLoginAttempts(0);
                user.setLockedAt(null);
                userRepository.save(user);

                return "Đã mở khóa tài khoản thành công cho người dùng ID: " + userId;
        }

        @Override
        @Transactional
        public AuthResponse oauthLogin(OAuthLoginRequest request) {
                // Xác minh token với Google/Facebook, chỉ tin dữ liệu do nhà cung cấp trả về
                OAuthTokenVerifier.OAuthUserInfo info = oauthTokenVerifier.verify(request.getProvider(),
                                request.getToken());
                String emailClean = info.email().toLowerCase().trim();

                User user = userRepository.findByEmail(emailClean).orElse(null);

                if (user == null) {
                        Role customerRole = roleRepository.findByName(RoleName.ROLE_CUSTOMER)
                                        .orElseGet(() -> roleRepository.save(Role.builder()
                                                        .name(RoleName.ROLE_CUSTOMER)
                                                        .displayName("Khách hàng")
                                                        .description("Tài khoản khách mua hàng")
                                                        .build()));
                        Set<Role> roles = new HashSet<>();
                        roles.add(customerRole);

                        user = User.builder()
                                        .email(emailClean)
                                        // Mật khẩu ngẫu nhiên: tài khoản OAuth không đăng nhập bằng mật khẩu
                                        .password(passwordEncoder.encode(UUID.randomUUID().toString()))
                                        .fullName(info.fullName() != null ? info.fullName() : emailClean)
                                        .avatarUrl(info.avatarUrl())
                                        .status("ACTIVE")
                                        .roles(roles)
                                        .build();
                        user.setEmailVerified(true);
                        user.setOauthProvider(info.provider());
                        user.setOauthProviderId(info.providerId());
                        user = userRepository.save(user);
                } else {
                        if ("LOCKED".equalsIgnoreCase(user.getStatus())) {
                                throw new LockedException("Tài khoản đã bị khóa");
                        }
                        // Email đã gắn với một tài khoản OAuth khác cùng nhà cung cấp -> từ chối
                        if (info.provider().equals(user.getOauthProvider())
                                        && user.getOauthProviderId() != null
                                        && !user.getOauthProviderId().equals(info.providerId())) {
                                throw new BadRequestException("Tài khoản đăng nhập không khớp với email này!");
                        }
                        // Liên kết lần đầu với tài khoản sẵn có (email đã được nhà cung cấp xác minh)
                        if (user.getOauthProviderId() == null) {
                                user.setOauthProvider(info.provider());
                                user.setOauthProviderId(info.providerId());
                        }
                        if (user.getAvatarUrl() == null) {
                                user.setAvatarUrl(info.avatarUrl());
                        }
                        user.setEmailVerified(true);
                        userRepository.save(user);
                }

                String token = tokenProvider.generateToken(user.getEmail());
                Set<String> roles = user.getRoles().stream()
                                .map(r -> r.getName().name())
                                .collect(Collectors.toSet());

                return AuthResponse.builder()
                                .accessToken(token)
                                .tokenType("Bearer")
                                .email(user.getEmail())
                                .fullName(user.getFullName())
                                .roles(roles)
                                .build();
        }
}
