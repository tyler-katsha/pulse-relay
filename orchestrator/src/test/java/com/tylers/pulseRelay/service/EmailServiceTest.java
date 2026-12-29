package com.tylers.pulseRelay.service;

import com.tylers.pulseRelay.dto.EmailRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Email Service Testing")
class EmailServiceTest {

    @Mock
    private JavaMailSender mailSender;

    @InjectMocks
    private EmailService emailService;

    private final String fromEmail = "noreply@pulserelay.dev";
    private final String frontendUrl = "http://localhost:5173";

    @BeforeEach
    public void init(){
        ReflectionTestUtils.setField(emailService, "fromEmail", fromEmail);
        ReflectionTestUtils.setField(emailService, "frontendUrl", frontendUrl);
    }

    @DisplayName("A valid MX Record")
    @Test
    void returnAValidMxRecord(){
        assertTrue(emailService.hasMXRecord("email@gmail.com"));
    }

    @DisplayName("A invalid MX Record")
    @Test
    void returnAInvalidMxRecord(){
        assertFalse(emailService.hasMXRecord("fake@invalid.com"));
    }

    @DisplayName("Send email successfully")
    @Test
    void sendEmailSuccessfully(){
        String token = UUID.randomUUID().toString();
        EmailRequest request = new EmailRequest("fake@gmail.com","Bob John", token);

        emailService.sendEmail(request);

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);

        verify(mailSender,times(1)).send(captor.capture());

        SimpleMailMessage sent = captor.getValue();
        assertEquals(fromEmail,sent.getFrom());
        assertThat(sent.getTo())
                .containsExactly("fake@gmail.com");
        assertThat(sent.getText())
                .contains("Bob John")
                .contains(frontendUrl + "/verify?token="+token);
    }

    @DisplayName("Swallow exception and log when mail sender fails")
    @Test
    void sendEmailFailureDoesNotThrow(){
        EmailRequest request = new EmailRequest("fake@gmail.com","Bob John", UUID.randomUUID().toString());
        doThrow(new MailSendException("SMTP down"))
                .when(mailSender)
                .send(any(SimpleMailMessage.class));

        assertDoesNotThrow(() -> emailService.sendEmail(request));

        verify(mailSender,times(1)).send(any(SimpleMailMessage.class));

    }
}