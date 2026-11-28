package com.cravedash.auth.service;

import com.cravedash.auth.dto.AuthDtos.LoginRequest;
import com.cravedash.auth.dto.AuthDtos.RegisterRequest;
import com.cravedash.auth.entity.Role;
import com.cravedash.auth.entity.User;
import com.cravedash.auth.repository.RefreshTokenRepository;
import com.cravedash.auth.repository.UserRepository;
import com.cravedash.common.exception.BusinessValidationException;
import com.cravedash.common.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceUnitTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    private AtomicInteger welcomeEmailsSent;
    private AuthService authService;
    private BCryptPasswordEncoder encoder;

    @BeforeEach
    void setUp() {
        encoder = new BCryptPasswordEncoder();
        welcomeEmailsSent = new AtomicInteger(0);
        WelcomeEmailService recordingEmailService = new WelcomeEmailService((org.springframework.mail.javamail.JavaMailSender) null, false, "no-reply@cravedash.com") {
            @Override
            public MailResult sendWelcomeEmailWithStatus(User user) {
                welcomeEmailsSent.incrementAndGet();
                return new MailResult(true, "SENT_VIA_SMTP");
            }
        };
        JwtTokenProvider jwt = new JwtTokenProvider(
                "CraveDashSuperSecretSigningKeyForJWTAuthentication2026!", 60_000, 120_000);
        authService = new AuthService(userRepository, refreshTokenRepository, encoder, jwt, recordingEmailService);
    }

    @Test
    void shouldRejectDuplicateUsernameOnRegister() {
        when(userRepository.existsByUsername("duplicate")).thenReturn(true);
        RegisterRequest req = new RegisterRequest("duplicate", "d@test.com", "Secret@1", "Dup User", null, Role.CUSTOMER);

        assertThrows(BusinessValidationException.class, () -> authService.register(req));
    }

    @Test
    void shouldRejectWrongPasswordOnLogin() {
        User user = new User();
        user.setId(1L);
        user.setUsername("john");
        user.setEmail("john@test.com");
        user.setPasswordHash(encoder.encode("Correct@123"));
        user.setRole(Role.CUSTOMER);
        user.setActive(true);

        when(userRepository.findByUsername("john")).thenReturn(Optional.of(user));
        assertThrows(BusinessValidationException.class,
                () -> authService.login(new LoginRequest("john", "WrongPass")));
        assertEquals(0, welcomeEmailsSent.get());
    }

    @Test
    void shouldIssueTokensAndSendWelcomeEmailOnRegistration() {
        when(userRepository.existsByUsername("newuser")).thenReturn(false);
        when(userRepository.existsByEmail("new@test.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(99L);
            return u;
        });

        var resp = authService.register(new RegisterRequest(
                "newuser", "new@test.com", "Pass@123", "New User", "9999999999", Role.CUSTOMER));
        assertNotNull(resp.accessToken());
        assertNotNull(resp.refreshToken());
        assertTrue(resp.welcomeEmailTriggered());
        assertEquals("SENT_VIA_SMTP", resp.welcomeEmailStatus());
        assertEquals(1, welcomeEmailsSent.get());
        assertEquals("newuser", resp.user().username());
    }

    @Test
    void shouldNotSendWelcomeEmailOnLogin() {
        User user = new User();
        user.setId(5L);
        user.setUsername("alice");
        user.setEmail("alice@cravedash.com");
        user.setFullName("Alice Wonder");
        user.setPasswordHash(encoder.encode("Alice@123"));
        user.setRole(Role.CUSTOMER);
        user.setActive(true);
        user.setWelcomeEmailSent(true);

        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user));

        var loginResp = authService.login(new LoginRequest("alice", "Alice@123"));
        assertFalse(loginResp.welcomeEmailTriggered());
        assertEquals("ALREADY_SENT", loginResp.welcomeEmailStatus());
        assertEquals(0, welcomeEmailsSent.get());
    }
}
