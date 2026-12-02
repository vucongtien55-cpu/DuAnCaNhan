package com.novamart.service.impl;

import com.novamart.dto.request.ForgotPasswordRequest;
import com.novamart.dto.request.ResetChannel;
import com.novamart.dto.request.ResetPasswordRequest;
import com.novamart.entity.PasswordResetCode;
import com.novamart.entity.Role;
import com.novamart.entity.RoleName;
import com.novamart.entity.User;
import com.novamart.exception.BadRequestException;
import com.novamart.exception.TooManyRequestsException;
import com.novamart.repository.PasswordResetCodeRepository;
import com.novamart.repository.UserRepository;
import com.novamart.security.LoginAttemptService;
import com.novamart.security.ResetCodeSender;
import com.novamart.security.ResetRequestLimiter;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceImplTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordResetCodeRepository codeRepository;
    @Mock private ResetCodeSender codeSender;
    @Mock private LoginAttemptService loginAttemptService;
    @Spy private PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    @Spy private ResetRequestLimiter requestLimiter = new ResetRequestLimiter();
    @InjectMocks private PasswordResetServiceImpl service;

    private User user;

    @BeforeEach
    void setUp() {
        user = User.builder().id(1L).email("a@example.com").phone("0912345678")
                .password("old").status("ACTIVE").tokenVersion(3).roles(Set.of()).build();
    }

    private PasswordResetCode code(String raw, LocalDateTime expiresAt) {
        return PasswordResetCode.builder().user(user).codeHash(passwordEncoder.encode(raw)).expiresAt(expiresAt).build();
    }

    private ForgotPasswordRequest forgot(ResetChannel channel, String identifier) {
        ForgotPasswordRequest request = new ForgotPasswordRequest();
        request.setChannel(channel);
        request.setIdentifier(identifier);
        return request;
    }

    private ResetPasswordRequest reset(String rawCode) {
        ResetPasswordRequest request = new ResetPasswordRequest();
        request.setChannel(ResetChannel.EMAIL);
        request.setIdentifier(" A@Example.com ");
        request.setCode(rawCode);
        request.setNewPassword("matkhaumoi1");
        return request;
    }

    private void givenStoredCode(PasswordResetCode stored) {
        when(userRepository.findByEmail("a@example.com")).thenReturn(Optional.of(user));
        when(codeRepository.findByUserIdWithLock(1L)).thenReturn(Optional.of(stored));
    }

    @Test
    void requestStoresHashOfTheSentCode() {
        when(userRepository.findByEmail("a@example.com")).thenReturn(Optional.of(user));

        service.requestCode(forgot(ResetChannel.EMAIL, "a@example.com"), "ip");

        ArgumentCaptor<String> sent = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<PasswordResetCode> saved = ArgumentCaptor.forClass(PasswordResetCode.class);
        verify(codeSender).send(eq(ResetChannel.EMAIL), eq("a@example.com"), sent.capture());
        verify(codeRepository).save(saved.capture());
        assertTrue(sent.getValue().matches("\\d{6}"));
        assertTrue(passwordEncoder.matches(sent.getValue(), saved.getValue().getCodeHash()));
    }

    @Test
    void unregisteredEmailIsReportedAndGetsNoCode() {
        BadRequestException error = assertThrows(BadRequestException.class,
                () -> service.requestCode(forgot(ResetChannel.EMAIL, "none@example.com"), "ip"));

        assertEquals("Email chưa được đăng ký tài khoản!", error.getMessage());

        verifyNoInteractions(codeSender, codeRepository);
    }

    @Test
    void secondRequestWithinCooldownIsRejected() {
        when(userRepository.findByEmail("a@example.com")).thenReturn(Optional.of(user));
        service.requestCode(forgot(ResetChannel.EMAIL, "a@example.com"), "ip");

        assertThrows(TooManyRequestsException.class,
                () -> service.requestCode(forgot(ResetChannel.EMAIL, "a@example.com"), "ip"));
    }

    @Test
    void phoneIsNormalizedAndSharedOrAdminNumbersAreIgnored() {
        List<String> variants = List.of("0912345678", "+84912345678");
        User admin = User.builder().id(2L).phone("0912345678").status("ACTIVE")
                .roles(Set.of(Role.builder().name(RoleName.ROLE_ADMIN).build())).build();
        when(userRepository.findByPhoneIn(variants))
                .thenReturn(List.of(user), List.of(user, admin), List.of(admin));

        service.requestCode(forgot(ResetChannel.PHONE, "+84 912 345 678"), "ip");
        verify(codeSender).send(eq(ResetChannel.PHONE), eq("0912345678"), anyString());
        clearInvocations(codeSender);

        // Dùng limiter mới để bỏ qua thời gian chờ giữa hai lần gửi
        for (int i = 0; i < 2; i++) {
            doReturn(true).when(requestLimiter).tryAcquire(anyString(), anyString());
            assertThrows(BadRequestException.class,
                    () -> service.requestCode(forgot(ResetChannel.PHONE, "0912345678"), "ip"));
        }
        verifyNoInteractions(codeSender);
    }

    @Test
    void correctCodeChangesPasswordRevokesTokensAndConsumesCode() {
        PasswordResetCode stored = code("123456", LocalDateTime.now().plusMinutes(5));
        givenStoredCode(stored);

        service.resetPassword(reset("123456"));

        assertTrue(passwordEncoder.matches("matkhaumoi1", user.getPassword()));
        assertEquals(4, user.getTokenVersion());
        verify(codeRepository).delete(stored);
    }

    @Test
    void wrongCodeIsCountedAndLocksAfterFiveAttempts() {
        PasswordResetCode stored = code("123456", LocalDateTime.now().plusMinutes(5));
        givenStoredCode(stored);

        for (int i = 0; i < 5; i++) {
            assertThrows(BadRequestException.class, () -> service.resetPassword(reset("000000")));
        }

        assertEquals(5, stored.getFailedAttempts());
        assertThrows(BadRequestException.class, () -> service.resetPassword(reset("123456")));
        assertEquals("old", user.getPassword());
    }

    @Test
    void expiredCodeIsRejected() {
        givenStoredCode(code("123456", LocalDateTime.now().minusSeconds(1)));

        assertThrows(BadRequestException.class, () -> service.resetPassword(reset("123456")));
        assertEquals("old", user.getPassword());
    }
}
