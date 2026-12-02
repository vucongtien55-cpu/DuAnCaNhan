package com.novamart.service.impl;

import com.novamart.dto.request.SaveBankAccountRequest;
import com.novamart.entity.BankAccountHistory;
import com.novamart.entity.Shop;
import com.novamart.entity.User;
import com.novamart.exception.BadRequestException;
import com.novamart.repository.*;
import com.novamart.security.LoginAttemptService;
import com.novamart.service.NotificationService;
import com.novamart.service.QrImageService;
import com.novamart.service.vietqr.BankDirectory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

// Số tài khoản trong test là dữ liệu giả
@ExtendWith(MockitoExtension.class)
class BankAccountServiceImplTest {

    @Mock private ShopRepository shopRepository;
    @Mock private UserRepository userRepository;
    @Mock private ShopOrderRepository shopOrderRepository;
    @Mock private BankAccountHistoryRepository historyRepository;
    @Mock private LoginAttemptService loginAttemptService;
    @Mock private NotificationService notificationService;
    @Mock private QrImageService qrImageService;
    @Spy private PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    @Spy private BankDirectory bankDirectory = new BankDirectory();
    @InjectMocks private BankAccountServiceImpl service;

    private Shop shop;

    @BeforeEach
    void setUp() {
        User seller = User.builder().id(1L).email("s@x.com").roles(Set.of())
                .password(passwordEncoder.encode("matkhau123")).build();
        shop = Shop.builder().id(5L).name("Shop").status("ACTIVE").owner(seller).build();
        ReflectionTestUtils.setField(service, "platformBin", "");
        ReflectionTestUtils.setField(service, "platformAccount", "");
        ReflectionTestUtils.setField(service, "platformName", "");
        lenient().when(userRepository.findByEmail(any())).thenReturn(Optional.of(seller));
        lenient().when(shopRepository.findByOwnerId(1L)).thenReturn(Optional.of(shop));
        lenient().when(shopRepository.findById(5L)).thenReturn(Optional.of(shop));
    }

    private SaveBankAccountRequest request(String account, String password) {
        SaveBankAccountRequest request = new SaveBankAccountRequest();
        request.setBankCode("970422");
        request.setAccountNumber(account);
        request.setAccountName("tai khoan thu");
        request.setAccountType("QRIBFTTA");
        request.setPassword(password);
        return request;
    }

    @Test
    void wrongPasswordChangesNothingAndCountsAsAFailedAttempt() {
        assertThrows(BadRequestException.class, () -> service.save("s@x.com", request("0000000001", "sai"), "ip"));

        assertNull(shop.getBankAccountNumber());
        verify(loginAttemptService).loginFailed("s@x.com", "ip");
        verify(historyRepository, never()).save(any());
    }

    @Test
    void newAccountStartsUnverifiedAndIsRecorded() {
        shop.setBankStatus("VERIFIED");

        service.save("s@x.com", request("0000 000 001", "matkhau123"), "1.2.3.4");

        assertEquals("0000000001", shop.getBankAccountNumber());
        assertEquals("TAI KHOAN THU", shop.getBankAccountName());
        assertEquals("UNVERIFIED", shop.getBankStatus());
        assertFalse(shop.acceptsTransfer());
        assertTrue(shop.getBankVerificationCode().matches("XM[A-Z2-9]{8}"));
        ArgumentCaptor<BankAccountHistory> history = ArgumentCaptor.forClass(BankAccountHistory.class);
        verify(historyRepository).save(history.capture());
        assertEquals("CHANGED", history.getValue().getAction());
        assertEquals("1.2.3.4", history.getValue().getIpAddress());
    }

    @Test
    void onlyAdminApprovalAfterSubmitMakesTheAccountUsable() {
        service.save("s@x.com", request("0000000001", "matkhau123"), "ip");
        assertThrows(BadRequestException.class, () -> service.approve("a@x.com", 5L, "ip"));
        // Sàn chưa có tài khoản nhận xác minh thì không gửi duyệt được
        assertThrows(BadRequestException.class, () -> service.submit("s@x.com", "ip"));

        ReflectionTestUtils.setField(service, "platformBin", "970436");
        ReflectionTestUtils.setField(service, "platformAccount", "0000000009");
        service.submit("s@x.com", "ip");
        assertEquals("PENDING", shop.getBankStatus());
        assertFalse(shop.acceptsTransfer());

        service.approve("a@x.com", 5L, "ip");
        assertTrue(shop.acceptsTransfer());
    }

    @Test
    void revokingHidesQrCodesOfUnpaidOrders() {
        service.save("s@x.com", request("0000000001", "matkhau123"), "ip");
        shop.setBankStatus("VERIFIED");

        service.revoke("a@x.com", 5L, "bi lo", "ip");

        assertEquals("REJECTED", shop.getBankStatus());
        verify(shopOrderRepository).disableTransfers(5L, "970422", "0000000001");
    }

    @Test
    void unknownBankIsRejected() {
        SaveBankAccountRequest request = request("0000000001", "matkhau123");
        request.setBankCode("123456");

        assertThrows(BadRequestException.class, () -> service.save("s@x.com", request, "ip"));
    }
}
