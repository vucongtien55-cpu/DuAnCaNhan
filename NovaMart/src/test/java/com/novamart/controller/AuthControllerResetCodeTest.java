package com.novamart.controller;

import com.novamart.dto.request.ForgotPasswordRequest;
import com.novamart.service.PasswordResetService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthControllerResetCodeTest {

    private Object dataFor(boolean showCode, String remoteAddress) {
        return dataFor(showCode, remoteAddress, null);
    }

    @Test
    void demoModeHidesCodeBehindAProxy() {
        assertNull(dataFor(true, "127.0.0.1", "203.0.113.9"));
    }

    private Object dataFor(boolean showCode, String remoteAddress, String forwardedFor) {
        PasswordResetService service = mock(PasswordResetService.class);
        when(service.requestCode(any(), any())).thenReturn("123456");
        AuthController controller = new AuthController();
        ReflectionTestUtils.setField(controller, "passwordResetService", service);
        ReflectionTestUtils.setField(controller, "showResetCode", showCode);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(remoteAddress);
        if (forwardedFor != null) {
            request.addHeader("X-Forwarded-For", forwardedFor);
        }
        return controller.forgotPassword(new ForgotPasswordRequest(), request).getBody().getData();
    }

    @Test
    void codeIsHiddenByDefault() {
        assertNull(dataFor(false, "127.0.0.1"));
    }

    @Test
    void demoModeShowsCodeToThisMachineOnly() {
        assertEquals(Map.of("devCode", "123456"), dataFor(true, "127.0.0.1"));
        assertEquals(Map.of("devCode", "123456"), dataFor(true, "0:0:0:0:0:0:0:1"));
        assertNull(dataFor(true, "192.168.1.20"));
    }
}
