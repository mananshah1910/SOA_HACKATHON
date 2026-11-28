package com.cravedash.auth.service;

import com.cravedash.auth.entity.Role;
import com.cravedash.auth.entity.User;
import jakarta.mail.Message;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WelcomeEmailServiceUnitTest {

    @Test
    void shouldSendHtmlMimeMessageWhenMailEnabled() throws Exception {
        List<MimeMessage> sentMessages = new ArrayList<>();
        JavaMailSenderImpl recordingSender = new JavaMailSenderImpl() {
            @Override
            public void send(MimeMessage mimeMessage) {
                sentMessages.add(mimeMessage);
            }
        };

        WelcomeEmailService service = new WelcomeEmailService(recordingSender, true, "no-reply@cravedash.com");
        User user = createUser();

        assertTrue(service.sendWelcomeEmail(user));
        assertEquals(1, sentMessages.size());
        MimeMessage msg = sentMessages.get(0);
        assertEquals("newfoodie@example.com", msg.getRecipients(Message.RecipientType.TO)[0].toString());
        assertTrue(msg.getSubject().contains("Welcome to CraveDash"));
        assertNotNull(msg.getContent());
    }

    @Test
    void shouldLogGracefullyWithoutCallingSmtpWhenMailDisabled() {
        List<MimeMessage> sentMessages = new ArrayList<>();
        JavaMailSenderImpl recordingSender = new JavaMailSenderImpl() {
            @Override
            public void send(MimeMessage mimeMessage) {
                sentMessages.add(mimeMessage);
            }
        };

        WelcomeEmailService service = new WelcomeEmailService(recordingSender, false, "no-reply@cravedash.com");
        User user = createUser();

        assertTrue(service.sendWelcomeEmail(user));
        assertTrue(sentMessages.isEmpty());
    }

    private User createUser() {
        User user = new User();
        user.setUsername("newfoodie");
        user.setEmail("newfoodie@example.com");
        user.setFullName("New Foodie");
        user.setRole(Role.CUSTOMER);
        return user;
    }
}
