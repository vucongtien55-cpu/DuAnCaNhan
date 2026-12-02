package com.novamart.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

class LoginAttemptServiceTest {

    private final LoginAttemptService service = new LoginAttemptService();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "maxAttemptsPerEmail", 5);
        ReflectionTestUtils.setField(service, "maxAttemptsPerIp", 20);
        ReflectionTestUtils.setField(service, "maxAttemptsPerEmailAllIps", 50);
        ReflectionTestUtils.setField(service, "lockMinutes", 15L);
    }

    private void fail(String email, String ip, int times) {
        for (int i = 0; i < times; i++) {
            service.loginFailed(email, ip);
        }
    }

    @Test
    void strangerCannotLockOutTheOwner() {
        fail("a@x.com", "stranger", 5);

        assertTrue(service.isBlocked("a@x.com", "stranger"));
        assertFalse(service.isBlocked("a@x.com", "owner"));
    }

    @Test
    void distributedGuessingIsStillBlocked() {
        for (int i = 0; i < 50; i++) {
            service.loginFailed("a@x.com", "ip" + i);
        }

        assertTrue(service.isBlocked("a@x.com", "another"));
        service.unlock("a@x.com");
        assertFalse(service.isBlocked("a@x.com", "another"));
    }
}
