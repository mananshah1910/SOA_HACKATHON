package com.cravedash.auth.service;

import com.cravedash.auth.entity.User;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

@Service
public class WelcomeEmailService {

    private static final Logger log = LoggerFactory.getLogger(WelcomeEmailService.class);

    private final JavaMailSender mailSender;
    private final boolean mailEnabled;
    private final String fromAddress;

    @Autowired
    public WelcomeEmailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${cravedash.mail.enabled:false}") boolean mailEnabled,
            @Value("${cravedash.mail.from:no-reply@cravedash.com}") String fromAddress) {
        this(mailSenderProvider.getIfAvailable(), mailEnabled, fromAddress);
    }

    public WelcomeEmailService(JavaMailSender mailSender, boolean mailEnabled, String fromAddress) {
        this.mailSender = mailSender;
        this.mailEnabled = mailEnabled;
        this.fromAddress = fromAddress;
        log.info("WelcomeEmailService initialized | mailEnabled={} | mailSenderPresent={} | from={}",
                mailEnabled, mailSender != null, fromAddress);
    }

    public record MailResult(boolean delivered, String status) {
    }

    /**
     * Sends a welcome email to a newly logged-in user.
     * Returns explicit delivery status: SENT_VIA_SMTP, LOG_ONLY_MAIL_DISABLED, LOG_ONLY_NO_MAIL_SENDER, or FAILED.
     */
    public MailResult sendWelcomeEmailWithStatus(User user) {
        String subject = "Welcome to CraveDash, " + user.getFullName() + "!";
        String htmlBody = buildHtmlBody(user);

        if (!mailEnabled) {
            log.info("[WELCOME EMAIL - LOG MODE (mail disabled)] To: {} | Subject: {} | User: {} ({})",
                    user.getEmail(), subject, user.getUsername(), user.getRole());
            return new MailResult(true, "LOG_ONLY_MAIL_DISABLED");
        }
        if (mailSender == null) {
            log.warn("[WELCOME EMAIL - LOG MODE (no JavaMailSender bean)] To: {} | Subject: {}",
                    user.getEmail(), subject);
            return new MailResult(true, "LOG_ONLY_NO_MAIL_SENDER");
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(fromAddress, "CraveDash Mobility Services");
            helper.setReplyTo(fromAddress);
            helper.setTo(user.getEmail());
            helper.setSubject(subject);
            helper.setText(buildPlainTextBody(user), htmlBody);
            mailSender.send(message);
            log.info("[WELCOME EMAIL - SENT VIA SMTP] From: {} -> To: {}", fromAddress, user.getEmail());
            return new MailResult(true, "SENT_VIA_SMTP");
        } catch (MailException | MessagingException | java.io.UnsupportedEncodingException ex) {
            log.error("[WELCOME EMAIL - SMTP FAILED] To: {} | Error: {}", user.getEmail(), ex.getMessage(), ex);
            return new MailResult(false, "FAILED: " + ex.getMessage());
        }
    }

    public boolean sendWelcomeEmail(User user) {
        return sendWelcomeEmailWithStatus(user).delivered();
    }

    private String buildPlainTextBody(User user) {
        return """
                Welcome to CraveDash, %s!

                Thanks for registering with CraveDash Mobility Services! Your account is now active and ready to use.

                Username: %s
                Email: %s
                Role: %s

                Explore live restaurant menus, place multi-item orders, and track your deliveries in real time.

                Happy ordering,
                The CraveDash Team
                """.formatted(
                user.getFullName(),
                user.getUsername(),
                user.getEmail(),
                user.getRole() != null ? user.getRole().name() : "CUSTOMER"
        );
    }

    private String buildHtmlBody(User user) {
        return """
                <div style="font-family: Arial, sans-serif; max-width: 600px; margin: 0 auto; padding: 24px; border: 1px solid #eee; border-radius: 8px;">
                    <h2 style="color: #e63946; margin-top: 0;">Welcome to CraveDash!</h2>
                    <p>Hi <strong>%s</strong>,</p>
                    <p>Thanks for registering with <strong>CraveDash Mobility Services</strong>! Your account is now active and ready to use.</p>
                    <div style="background: #f8f9fa; padding: 14px; border-radius: 6px; margin: 16px 0;">
                        <p style="margin: 4px 0;"><strong>Username:</strong> %s</p>
                        <p style="margin: 4px 0;"><strong>Email:</strong> %s</p>
                        <p style="margin: 4px 0;"><strong>Role:</strong> %s</p>
                    </div>
                    <p>Explore live restaurant menus, place multi-item orders, and track your deliveries in real time.</p>
                    <p style="color: #666; font-size: 13px; margin-top: 24px;">Happy ordering,<br/>The CraveDash Team</p>
                </div>
                """.formatted(
                escapeHtml(user.getFullName()),
                escapeHtml(user.getUsername()),
                escapeHtml(user.getEmail()),
                user.getRole() != null ? user.getRole().name() : "CUSTOMER"
        );
    }

    private String escapeHtml(String input) {
        if (input == null) {
            return "";
        }
        return input.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
