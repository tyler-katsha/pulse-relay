package com.tylers.pulseRelay.service;

import com.tylers.pulseRelay.dto.EmailRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.xbill.DNS.Lookup;
import org.xbill.DNS.Record;
import org.xbill.DNS.TextParseException;
import org.xbill.DNS.Type;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailService {

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username}")
    private String fromEmail;

    @Value("${app.frontend-url}")
    private String frontendUrl;

    public boolean hasMXRecord(String email) {
        if (email == null || !email.contains("@")) {
            return false;
        }

        try {
            String domain = email.substring(email.indexOf("@") + 1).trim();
            if (domain.isEmpty()) {
                return false;
            }

            Lookup lookup = new Lookup(domain, Type.MX);
            Record[] records = lookup.run();

            return records != null && records.length > 0;
        } catch (TextParseException | IllegalArgumentException e) {
            return false;
        }
    }

    @Async
    public void sendEmail(EmailRequest request) {
        String verificationLink = frontendUrl + "/verify?token=" + request.token();
        
        SimpleMailMessage message = getSimpleMailMessage(request, verificationLink);

        try {
            mailSender.send(message);
            log.info("Verification email sent to {}", request.email());
        } catch (Exception ex) {
            log.error("Failed to send verification email to {}", request.email(), ex);
        }
    }

    private SimpleMailMessage getSimpleMailMessage(EmailRequest request, String verificationLink) {
        String text = String.format("""
                Hi %s,
                
                Welcome to PulseRelay! Click the link below to activate your account:
                
                %s
                
                This link expires in 15 minutes. If you did not create an account, you can ignore this email
                """, request.fullName(), verificationLink);

        SimpleMailMessage message = new SimpleMailMessage();

        message.setFrom(fromEmail);
        message.setTo(request.email());
        message.setSubject("Verify your pulseRelay account");
        message.setText(text);
        return message;
    }
}
