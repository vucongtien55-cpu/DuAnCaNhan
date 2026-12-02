package com.novamart.service.impl;

import com.novamart.dto.request.SaveBankAccountRequest;
import com.novamart.dto.response.BankAccountResponse;
import com.novamart.dto.response.BankQrPreviewResponse;
import com.novamart.entity.BankAccountHistory;
import com.novamart.entity.Shop;
import com.novamart.entity.User;
import com.novamart.exception.BadRequestException;
import com.novamart.exception.ResourceNotFoundException;
import com.novamart.exception.TooManyRequestsException;
import com.novamart.repository.BankAccountHistoryRepository;
import com.novamart.repository.ShopOrderRepository;
import com.novamart.repository.ShopRepository;
import com.novamart.repository.UserRepository;
import com.novamart.security.LoginAttemptService;
import com.novamart.service.BankAccountService;
import com.novamart.service.NotificationService;
import com.novamart.service.QrImageService;
import com.novamart.service.vietqr.BankDirectory;
import com.novamart.service.vietqr.VietQrCodec;
import com.novamart.service.vietqr.VietQrData;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Service
public class BankAccountServiceImpl implements BankAccountService {

    // Bỏ các ký tự dễ nhìn nhầm (0/O, 1/I)
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final BigDecimal VERIFY_AMOUNT = BigDecimal.valueOf(2000);
    private final SecureRandom random = new SecureRandom();

    @Autowired private ShopRepository shopRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private ShopOrderRepository shopOrderRepository;
    @Autowired private BankAccountHistoryRepository historyRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private LoginAttemptService loginAttemptService;
    @Autowired private NotificationService notificationService;
    @Autowired private QrImageService qrImageService;
    @Autowired private BankDirectory bankDirectory;

    // Tài khoản của sàn để người bán chuyển ngược khi xác minh
    @Value("${app.platform.bank-bin:}")
    private String platformBin;
    @Value("${app.platform.bank-account:}")
    private String platformAccount;
    @Value("${app.platform.bank-name:}")
    private String platformName;

    @Override
    public BankQrPreviewResponse readQr(String sellerEmail, MultipartFile file) {
        ownShop(sellerEmail);
        VietQrData data = VietQrCodec.parse(qrImageService.decode(file));
        requireSupportedBank(data.bankBin());
        return new BankQrPreviewResponse(data.bankBin(), bankDirectory.nameOf(data.bankBin()),
                data.accountNumber(), data.serviceType());
    }

    @Override
    @Transactional(readOnly = true)
    public BankAccountResponse getMine(String sellerEmail) {
        return toResponse(ownShop(sellerEmail), true);
    }

    @Override
    @Transactional
    public BankAccountResponse save(String sellerEmail, SaveBankAccountRequest request, String clientIp) {
        Shop shop = ownShop(sellerEmail);
        requireActive(shop);
        requirePassword(shop.getOwner(), request.getPassword(), clientIp);

        String number = request.getAccountNumber().replaceAll("\\s", "");
        String name = request.getAccountName().trim().toUpperCase(Locale.ROOT);
        VietQrCodec.validateAccount(request.getBankCode(), number, request.getAccountType());
        requireSupportedBank(request.getBankCode());

        if (Objects.equals(shop.getBankCode(), request.getBankCode())
                && Objects.equals(shop.getBankAccountNumber(), number)
                && Objects.equals(shop.getBankAccountName(), name)
                && Objects.equals(shop.getBankAccountType(), request.getAccountType())) {
            throw new BadRequestException("Thông tin tài khoản không có gì thay đổi!");
        }

        shop.setBankCode(request.getBankCode());
        shop.setBankAccountNumber(number);
        shop.setBankAccountName(name);
        shop.setBankAccountType(request.getAccountType());
        // Tài khoản mới phải xác minh lại từ đầu
        shop.setBankStatus("UNVERIFIED");
        shop.setBankVerificationCode(newCode());
        shop.setBankNote(null);
        shopRepository.save(shop);
        record(shop, "CHANGED", shop.getOwner(), clientIp, null);
        notificationService.notify(shop.getOwner(),
                "Tài khoản nhận tiền của gian hàng vừa được thay đổi", "/seller-dashboard.html");
        return toResponse(shop, true);
    }

    @Override
    @Transactional
    public BankAccountResponse remove(String sellerEmail, String password, String clientIp) {
        Shop shop = ownShop(sellerEmail);
        requirePassword(shop.getOwner(), password, clientIp);
        if (shop.getBankAccountNumber() == null) {
            throw new BadRequestException("Gian hàng chưa khai báo tài khoản");
        }
        record(shop, "REMOVED", shop.getOwner(), clientIp, null);
        shop.setBankCode(null);
        shop.setBankAccountNumber(null);
        shop.setBankAccountName(null);
        shop.setBankAccountType(null);
        shop.setBankStatus(null);
        shop.setBankVerificationCode(null);
        shop.setBankNote(null);
        shopRepository.save(shop);
        notificationService.notify(shop.getOwner(),
                "Tài khoản nhận tiền của gian hàng vừa được thay đổi", "/seller-dashboard.html");
        return toResponse(shop, true);
    }

    @Override
    @Transactional
    public BankAccountResponse submit(String sellerEmail, String clientIp) {
        Shop shop = ownShop(sellerEmail);
        requireActive(shop);
        if (!"UNVERIFIED".equals(shop.getBankStatus()) && !"REJECTED".equals(shop.getBankStatus())) {
            throw new BadRequestException("Tài khoản này không ở trạng thái chờ gửi xác minh!");
        }
        if (!platformConfigured()) {
            throw new BadRequestException("Sàn chưa cấu hình tài khoản nhận xác minh, vui lòng liên hệ quản trị viên!");
        }
        shop.setBankStatus("PENDING");
        shop.setBankNote(null);
        shopRepository.save(shop);
        record(shop, "SUBMITTED", shop.getOwner(), clientIp, null);
        return toResponse(shop, true);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BankAccountResponse> listByStatus(String status) {
        return shopRepository.findByBankStatusOrderByUpdatedAtDesc(status).stream()
                .map(shop -> toResponse(shop, true))
                .toList();
    }

    @Override
    @Transactional
    public BankAccountResponse approve(String adminEmail, Long shopId, String clientIp) {
        Shop shop = shopById(shopId);
        requireStatus(shop, "PENDING");
        shop.setBankStatus("VERIFIED");
        shop.setBankNote(null);
        shopRepository.save(shop);
        record(shop, "APPROVED", user(adminEmail), clientIp, null);
        notificationService.notify(shop.getOwner(),
                "Tài khoản nhận tiền đã được xác minh", "/seller-dashboard.html");
        return toResponse(shop, true);
    }

    @Override
    @Transactional
    public BankAccountResponse reject(String adminEmail, Long shopId, String reason, String clientIp) {
        Shop shop = shopById(shopId);
        requireStatus(shop, "PENDING");
        return refuse(shop, "REJECTED", user(adminEmail), reason, clientIp);
    }

    @Override
    @Transactional
    public BankAccountResponse revoke(String adminEmail, Long shopId, String reason, String clientIp) {
        Shop shop = shopById(shopId);
        requireStatus(shop, "VERIFIED");
        shopOrderRepository.disableTransfers(shop.getId(), shop.getBankCode(), shop.getBankAccountNumber());
        return refuse(shop, "REVOKED", user(adminEmail), reason, clientIp);
    }

    private BankAccountResponse refuse(Shop shop, String action, User admin, String reason, String clientIp) {
        if (reason == null || reason.isBlank()) {
            throw new BadRequestException("Vui lòng nhập lý do");
        }
        com.novamart.dto.request.InputRules.requireMaxLength(reason, 500, "Lý do từ chối");
        shop.setBankStatus("REJECTED");
        shop.setBankNote(reason);
        shop.setBankVerificationCode(newCode());
        shopRepository.save(shop);
        record(shop, action, admin, clientIp, reason);
        notificationService.notify(shop.getOwner(),
                "Tài khoản nhận tiền không được chấp nhận: " + reason, "/seller-dashboard.html");
        return toResponse(shop, true);
    }

    // Chặn dò mật khẩu bằng phiên đăng nhập bị lấy cắp
    private void requirePassword(User user, String password, String clientIp) {
        if (loginAttemptService.isBlocked(user.getEmail(), clientIp)) {
            throw new TooManyRequestsException("Bạn đã đăng nhập sai quá nhiều lần. Vui lòng thử lại sau ít phút!");
        }
        if (password == null || password.getBytes(StandardCharsets.UTF_8).length > 72
                || !passwordEncoder.matches(password, user.getPassword())) {
            loginAttemptService.loginFailed(user.getEmail(), clientIp);
            throw new BadRequestException("Mật khẩu hiện tại không đúng!");
        }
    }

    private void record(Shop shop, String action, User actor, String clientIp, String note) {
        historyRepository.save(BankAccountHistory.builder()
                .shop(shop)
                .action(action)
                .bankCode(shop.getBankCode())
                .accountNumber(shop.getBankAccountNumber())
                .accountName(shop.getBankAccountName())
                .actor(actor)
                .ipAddress(clientIp)
                .note(note)
                .build());
    }

    private BankAccountResponse toResponse(Shop shop, boolean withHistory) {
        boolean needsTransfer = shop.getBankStatus() != null && !"VERIFIED".equals(shop.getBankStatus());
        return BankAccountResponse.builder()
                .shopId(shop.getId())
                .shopName(shop.getName())
                .bankCode(shop.getBankCode())
                .bankName(shop.getBankCode() == null ? null : bankDirectory.nameOf(shop.getBankCode()))
                .accountNumber(shop.getBankAccountNumber())
                .accountName(shop.getBankAccountName())
                .accountType(shop.getBankAccountType())
                .status(shop.getBankStatus())
                .note(shop.getBankNote())
                .verificationCode(needsTransfer ? shop.getBankVerificationCode() : null)
                .platform(needsTransfer ? platformAccountFor(shop.getBankVerificationCode()) : null)
                .history(withHistory ? history(shop.getId()) : null)
                .build();
    }

    private List<BankAccountResponse.History> history(Long shopId) {
        return historyRepository.findTop20ByShopIdOrderByCreatedAtDescIdDesc(shopId).stream()
                .map(h -> BankAccountResponse.History.builder()
                        .action(h.getAction())
                        .bankName(h.getBankCode() == null ? null : bankDirectory.nameOf(h.getBankCode()))
                        .accountNumber(mask(h.getAccountNumber()))
                        .actorEmail(h.getActor().getEmail())
                        .ipAddress(h.getIpAddress())
                        .note(h.getNote())
                        .createdAt(h.getCreatedAt())
                        .build())
                .toList();
    }

    private static String mask(String number) {
        if (number == null) return null;
        return "••••" + number.substring(Math.max(0, number.length() - 4));
    }

    private boolean platformConfigured() {
        return bankDirectory.supports(platformBin) && !platformAccount.isBlank();
    }

    private BankAccountResponse.PlatformAccount platformAccountFor(String code) {
        if (!platformConfigured()) return null;
        return BankAccountResponse.PlatformAccount.builder()
                .bankName(bankDirectory.nameOf(platformBin))
                .accountNumber(platformAccount)
                .accountName(platformName)
                .qrImage(qrImageService.toDataUri(VietQrCodec.build(
                        platformBin, platformAccount, VietQrData.TO_ACCOUNT, VERIFY_AMOUNT, code)))
                .build();
    }

    private String newCode() {
        StringBuilder code = new StringBuilder("XM");
        for (int i = 0; i < 8; i++) {
            code.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
        }
        return code.toString();
    }

    private void requireSupportedBank(String bin) {
        if (!bankDirectory.supports(bin)) {
            throw new BadRequestException("Ngân hàng này chưa được hỗ trợ chuyển khoản VietQR");
        }
    }

    private static void requireActive(Shop shop) {
        if (!"ACTIVE".equals(shop.getStatus())) {
            throw new BadRequestException("Gian hàng của bạn chưa được duyệt hoặc đang bị khóa!");
        }
    }

    private static void requireStatus(Shop shop, String status) {
        if (!status.equals(shop.getBankStatus())) {
            throw new BadRequestException("Trạng thái tài khoản đã thay đổi, vui lòng tải lại trang!");
        }
    }

    private User user(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));
    }

    private Shop ownShop(String sellerEmail) {
        return shopRepository.findByOwnerId(user(sellerEmail).getId())
                .orElseThrow(() -> new ResourceNotFoundException("Bạn chưa sở hữu gian hàng nào"));
    }

    private Shop shopById(Long shopId) {
        return shopRepository.findById(shopId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy gian hàng"));
    }
}
