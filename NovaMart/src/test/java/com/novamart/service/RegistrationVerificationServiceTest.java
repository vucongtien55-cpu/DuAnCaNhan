package com.novamart.service;

import com.novamart.entity.RegistrationCode;
import com.novamart.entity.User;
import com.novamart.exception.BadRequestException;
import com.novamart.repository.RegistrationCodeRepository;
import com.novamart.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RegistrationVerificationServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private RegistrationCodeRepository codeRepository;
    @Spy private PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    @InjectMocks private RegistrationVerificationService service;

    private final User user = User.builder().id(1L).email("a@x.com").emailVerified(false).build();

    private RegistrationCode stored(LocalDateTime expiresAt) {
        RegistrationCode record = RegistrationCode.builder().user(user)
                .codeHash(passwordEncoder.encode("123456")).expiresAt(expiresAt).build();
        when(userRepository.findByEmail("a@x.com")).thenReturn(Optional.of(user));
        when(codeRepository.findByUserIdWithLock(1L)).thenReturn(Optional.of(record));
        return record;
    }

    @Test
    void correctCodeVerifiesOnce() {
        stored(LocalDateTime.now().plusMinutes(5));

        service.verify(" A@X.com ", "123456");

        assertTrue(user.isEmailVerified());
        assertThrows(BadRequestException.class, () -> service.verify("a@x.com", "123456"));
    }

    @Test
    void wrongCodesAreCountedAndLockTheCode() {
        RegistrationCode record = stored(LocalDateTime.now().plusMinutes(5));

        for (int i = 0; i < 5; i++) {
            assertThrows(BadRequestException.class, () -> service.verify("a@x.com", "000000"));
        }

        assertEquals(5, record.getFailedAttempts());
        assertThrows(BadRequestException.class, () -> service.verify("a@x.com", "123456"));
        assertFalse(user.isEmailVerified());
    }

    @Test
    void expiredCodeIsRefused() {
        stored(LocalDateTime.now().minusSeconds(1));

        assertThrows(BadRequestException.class, () -> service.verify("a@x.com", "123456"));
        assertFalse(user.isEmailVerified());
    }
}
