package com.novamart.security;

import com.novamart.dto.request.ResetChannel;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ResetCodeSenderTest {

    private final JavaMailSender mailSender = mock(JavaMailSender.class);

    @SuppressWarnings("unchecked")
    private ResetCodeSender sender(JavaMailSender available) {
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(available);
        return new ResetCodeSender(provider, "shop@example.com", false);
    }

    @Test
    void emailChannelSendsTheCodeToTheUser() {
        sender(mailSender).send(ResetChannel.EMAIL, "a@example.com", "123456");

        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, timeout(2000)).send(message.capture());
        assertArrayEquals(new String[]{"a@example.com"}, message.getValue().getTo());
        assertEquals("shop@example.com", message.getValue().getFrom());
        assertTrue(message.getValue().getText().contains("123456"));
    }

    @Test
    void phoneChannelNeverUsesEmail() {
        sender(mailSender).send(ResetChannel.PHONE, "0912345678", "123456");

        verifyNoInteractions(mailSender);
    }

    @Test
    void missingSmtpConfigurationDoesNotFail() {
        assertDoesNotThrow(() -> sender(null).send(ResetChannel.EMAIL, "a@example.com", "123456"));
    }
}
