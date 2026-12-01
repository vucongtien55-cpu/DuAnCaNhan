package com.novamart.service.impl;

import com.novamart.dto.request.LoginRequest;
import com.novamart.dto.request.RegisterRequest;
import com.novamart.dto.response.AuthResponse;
import com.novamart.entity.Role;
import com.novamart.entity.RoleName;
import com.novamart.entity.User;
import com.novamart.exception.BadRequestException;
import com.novamart.exception.TooManyRequestsException;
import com.novamart.repository.RoleRepository;
import com.novamart.repository.UserRepository;
import com.novamart.security.JwtTokenProvider;
import com.novamart.security.LoginAttemptService;
import com.novamart.service.AuthService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AuthServiceImpl implements AuthService {

    // BCrypt chỉ xử lý tối đa 72 byte, Spring Security 6.4+ ném lỗi nếu dài hơn
    private static final int BCRYPT_MAX_BYTES = 72;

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
    private LoginAttemptService loginAttemptService;

    @Autowired
    private com.novamart.service.RegistrationVerificationService verificationService;

    @Override
    @Transactional
    public String register(RegisterRequest request) {
        // Chuẩn hóa email về dạng chữ thường và loại bỏ khoảng trắng thừa
        String emailClean = request.getEmail().toLowerCase(Locale.ROOT).trim();

        // Mật khẩu chứa ký tự có dấu có thể vượt 72 byte dù chưa tới 72 ký tự
        if (exceedsBcryptLimit(request.getPassword())) {
            throw new BadRequestException("Mật khẩu quá dài, vui lòng dùng mật khẩu ngắn hơn");
        }

        // Kiểm tra xem email đã được đăng ký trước đó chưa
        if (userRepository.existsByEmail(emailClean)) {
            throw new BadRequestException("Email này đã được sử dụng trên hệ thống!");
        }

        // Tìm vai trò mặc định Khách hàng (ROLE_CUSTOMER), nếu chưa có trong DB thì tự khởi tạo
        Role customerRole = roleRepository.findByName(RoleName.ROLE_CUSTOMER)
                .orElseGet(() -> roleRepository.save(Role.builder()
                        .name(RoleName.ROLE_CUSTOMER)
                        .displayName("Khách hàng")
                        .description("Tài khoản khách mua hàng")
                        .build()));

        Set<Role> roles = new HashSet<>();
        roles.add(customerRole);

        // Số điện thoại bỏ trống thì lưu NULL thay vì chuỗi rỗng
        String phone = StringUtils.hasText(request.getPhone()) ? request.getPhone().trim() : null;
        if (phone != null) {
            // Lưu một dạng duy nhất (0xxx) để một số không dùng được cho hai tài khoản
            if (phone.startsWith("+84")) {
                phone = "0" + phone.substring(3);
            }
            if (userRepository.existsByPhoneIn(java.util.List.of(phone, "+84" + phone.substring(1)))) {
                throw new BadRequestException("Số điện thoại này đã được sử dụng trên hệ thống!");
            }
        }

        // Mã hóa mật khẩu bằng BCrypt trước khi lưu vào database
        User user = User.builder()
                .email(emailClean)
                .password(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName().trim())
                .phone(phone)
                .status("ACTIVE")
                // Không bắt xác minh thì coi như đã xác minh, để sau này bật cờ không khóa tài khoản này
                .emailVerified(!verificationService.isRequired())
                .roles(roles)
                .build();

        // Hai request cùng email đến đồng thời đều qua được existsByEmail, ràng buộc UNIQUE sẽ chặn request sau.
        // saveAndFlush để lỗi xảy ra ngay tại đây (thay vì lúc commit) và trả về thông báo rõ ràng.
        try {
            userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw new BadRequestException("Email này đã được sử dụng trên hệ thống!");
        }
        return "Đăng ký tài khoản thành công!";
    }

    @Override
    public AuthResponse login(LoginRequest request, String clientIp) {
        String emailClean = request.getEmail().toLowerCase(Locale.ROOT).trim();

        // Chặn tạm thời nếu email hoặc IP này đã đăng nhập sai quá nhiều lần
        if (loginAttemptService.isBlocked(emailClean, clientIp)) {
            throw new TooManyRequestsException("Bạn đã đăng nhập sai quá nhiều lần. Vui lòng thử lại sau ít phút!");
        }

        Authentication authentication;
        try {
            // Mật khẩu vượt giới hạn BCrypt chắc chắn sai, coi như sai thông tin đăng nhập
            if (exceedsBcryptLimit(request.getPassword())) {
                throw new BadCredentialsException("Mật khẩu vượt quá giới hạn BCrypt");
            }

            // Thực hiện xác thực người dùng qua Spring Security AuthenticationManager
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(emailClean, request.getPassword())
            );
        } catch (BadCredentialsException e) {
            loginAttemptService.loginFailed(emailClean, clientIp);
            throw e;
        }

        loginAttemptService.loginSucceeded(emailClean, clientIp);

        User user = userRepository.findByEmail(emailClean)
                .orElseThrow(() -> new BadRequestException("Không tìm thấy thông tin tài khoản"));

        // Kiểm tra sau khi mật khẩu đúng, để người khác không dò được tài khoản nào chưa xác minh
        if (verificationService.isRequired() && !user.isEmailVerified()) {
            throw new BadRequestException("Tài khoản chưa xác minh. Vui lòng nhập mã xác minh!");
        }

        // Tạo JWT Access Token dựa trên email và phiên bản token hiện tại
        String token = tokenProvider.generateToken(authentication.getName(), user.getTokenVersion());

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

    @Override
    @Transactional
    public void logout(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BadRequestException("Không tìm thấy thông tin tài khoản"));

        // Tăng phiên bản để mọi token đã cấp (trên mọi thiết bị) không còn hợp lệ
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
    }

    private boolean exceedsBcryptLimit(String password) {
        return password != null && password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES;
    }
}
