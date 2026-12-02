package com.novamart.service.impl;

import com.novamart.dto.request.ChangePasswordRequest;
import com.novamart.dto.request.UpdateProfileRequest;
import com.novamart.entity.User;
import com.novamart.exception.BadRequestException;
import com.novamart.repository.UserRepository;
import com.novamart.security.JwtTokenProvider;
import com.novamart.security.LoginAttemptService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock private UserRepository userRepository;
    @Mock private JwtTokenProvider tokenProvider;
    @Mock private LoginAttemptService loginAttemptService;
    @Spy private PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    @InjectMocks private UserServiceImpl service;

    private User user;

    @BeforeEach
    void setUp() {
        user = User.builder().id(1L).email("a@x.com").fullName("A").phone("0911111111")
                .password(passwordEncoder.encode("matkhaucu1")).tokenVersion(2).roles(Set.of()).build();
        when(userRepository.findByEmail("a@x.com")).thenReturn(Optional.of(user));
    }

    private ChangePasswordRequest passwords(String current, String next) {
        ChangePasswordRequest request = new ChangePasswordRequest();
        request.setCurrentPassword(current);
        request.setNewPassword(next);
        return request;
    }

    @Test
    void changingPasswordRevokesOldTokensAndReturnsANewOne() {
        when(tokenProvider.generateToken("a@x.com", 3)).thenReturn("token-moi");

        assertEquals("token-moi", service.changePassword("a@x.com", passwords("matkhaucu1", "matkhaumoi2"), "ip"));
        assertTrue(passwordEncoder.matches("matkhaumoi2", user.getPassword()));
        assertEquals(3, user.getTokenVersion());
    }

    @Test
    void wrongOrUnchangedPasswordIsRejected() {
        assertThrows(BadRequestException.class,
                () -> service.changePassword("a@x.com", passwords("sai", "matkhaumoi2"), "ip"));
        verify(loginAttemptService).loginFailed("a@x.com", "ip");
        assertThrows(BadRequestException.class,
                () -> service.changePassword("a@x.com", passwords("matkhaucu1", "matkhaucu1"), "ip"));
        assertEquals(2, user.getTokenVersion());
    }

    @Test
    void profileCannotTakeAnotherAccountsPhone() {
        when(userRepository.existsByPhoneIn(List.of("0922222222", "+84922222222"))).thenReturn(true);
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setFullName("B");
        request.setPhone("+84 922 222 222");
        request.setCurrentPassword("matkhaucu1");

        assertThrows(BadRequestException.class, () -> service.updateProfile("a@x.com", request, "ip"));
        assertEquals("0911111111", user.getPhone());
    }

    @Test
    void changingThePhoneNeedsThePasswordButRenamingDoesNot() {
        when(userRepository.save(user)).thenReturn(user);
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setFullName("Ten moi");
        request.setPhone("0911111111");
        service.updateProfile("a@x.com", request, "ip");
        assertEquals("Ten moi", user.getFullName());

        request.setPhone("0933333333");
        assertThrows(BadRequestException.class, () -> service.updateProfile("a@x.com", request, "ip"));
        request.setCurrentPassword("sai");
        assertThrows(BadRequestException.class, () -> service.updateProfile("a@x.com", request, "ip"));
        request.setCurrentPassword("matkhaucu1");
        service.updateProfile("a@x.com", request, "ip");
        assertEquals("0933333333", user.getPhone());
    }
}
