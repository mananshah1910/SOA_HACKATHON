package com.cravedash.auth.service;

import com.cravedash.auth.dto.AuthDtos.*;
import com.cravedash.auth.entity.RefreshToken;
import com.cravedash.auth.entity.Role;
import com.cravedash.auth.entity.User;
import com.cravedash.auth.repository.RefreshTokenRepository;
import com.cravedash.auth.repository.UserRepository;
import com.cravedash.common.exception.BusinessValidationException;
import com.cravedash.common.exception.ResourceNotFoundException;
import com.cravedash.common.security.JwtTokenProvider;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final WelcomeEmailService welcomeEmailService;

    public AuthService(UserRepository userRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder,
                       JwtTokenProvider jwtTokenProvider,
                       WelcomeEmailService welcomeEmailService) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.welcomeEmailService = welcomeEmailService;
    }

    @Transactional
    public AuthTokenResponse register(RegisterRequest request) {
        String normalizedUsername = request.username().trim().toLowerCase();
        String normalizedEmail = request.email().trim().toLowerCase();

        if (userRepository.existsByUsername(normalizedUsername)) {
            throw new BusinessValidationException("Username '" + normalizedUsername + "' is already taken.");
        }
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new BusinessValidationException("Email '" + normalizedEmail + "' is already registered.");
        }

        User user = new User();
        user.setUsername(normalizedUsername);
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFullName(request.fullName().trim());
        user.setPhone(request.phone());
        user.setRole(request.role() != null ? request.role() : Role.CUSTOMER);
        user.setActive(true);

        User saved = userRepository.save(user);

        var mailResult = welcomeEmailService.sendWelcomeEmailWithStatus(saved);
        boolean welcomeTriggered = false;
        if (mailResult.delivered()) {
            saved.setWelcomeEmailSent(true);
            userRepository.save(saved);
            welcomeTriggered = true;
        }

        return issueTokens(saved, welcomeTriggered, mailResult.status());
    }

    @Transactional
    public AuthTokenResponse login(LoginRequest request) {
        String identifier = request.usernameOrEmail().trim().toLowerCase();
        User user = userRepository.findByUsername(identifier)
                .or(() -> userRepository.findByEmail(identifier))
                .orElseThrow(() -> new BusinessValidationException("Invalid username/email or password."));

        if (!user.isActive()) {
            throw new BusinessValidationException("User account is deactivated.");
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BusinessValidationException("Invalid username/email or password.");
        }

        String emailStatus = user.isWelcomeEmailSent() ? "ALREADY_SENT" : "NOT_APPLICABLE";
        return issueTokens(user, false, emailStatus);
    }

    @Transactional
    public AuthTokenResponse refresh(RefreshRequest request) {
        String tokenStr = request.refreshToken().trim();
        if (!jwtTokenProvider.validateToken(tokenStr)) {
            throw new BusinessValidationException("Invalid or expired refresh token.");
        }

        RefreshToken stored = refreshTokenRepository.findByTokenAndRevokedFalse(tokenStr)
                .orElseThrow(() -> new BusinessValidationException("Refresh token not found or revoked."));

        if (stored.getExpiresAt().isBefore(Instant.now())) {
            stored.setRevoked(true);
            refreshTokenRepository.save(stored);
            throw new BusinessValidationException("Refresh token has expired.");
        }

        stored.setRevoked(true);
        refreshTokenRepository.save(stored);
        return issueTokens(stored.getUser(), false, "REFRESH");
    }

    public TokenValidationResponse validateToken(String token) {
        if (token == null || token.isBlank() || !jwtTokenProvider.validateToken(token)) {
            return new TokenValidationResponse(false, null, null, null, null);
        }
        return new TokenValidationResponse(
                true,
                jwtTokenProvider.getUserId(token),
                jwtTokenProvider.getUsername(token),
                jwtTokenProvider.getEmail(token),
                jwtTokenProvider.getRole(token)
        );
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfileByUsername(String username) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + username));
        return toProfile(user);
    }

    @Transactional(readOnly = true)
    public List<UserProfileResponse> listAllUsers() {
        return userRepository.findAll().stream().map(this::toProfile).toList();
    }

    @Transactional
    public UserProfileResponse updateUserStatus(Long id, boolean active) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
        user.setActive(active);
        return toProfile(userRepository.save(user));
    }

    @Transactional
    public void deleteUser(Long id) {
        if (!userRepository.existsById(id)) {
            throw new ResourceNotFoundException("User not found with id: " + id);
        }
        refreshTokenRepository.deleteByUserId(id);
        userRepository.deleteById(id);
    }

    private AuthTokenResponse issueTokens(User user, boolean welcomeEmailTriggered, String welcomeEmailStatus) {
        String accessToken = jwtTokenProvider.generateAccessToken(
                user.getId(), user.getUsername(), user.getEmail(), user.getRole().name());
        String refreshTokenValue = jwtTokenProvider.generateRefreshToken(user.getId(), user.getUsername());

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setToken(refreshTokenValue);
        refreshToken.setUser(user);
        refreshToken.setExpiresAt(Instant.now().plusMillis(jwtTokenProvider.getRefreshExpirationMs()));
        refreshToken.setRevoked(false);
        refreshTokenRepository.save(refreshToken);

        return new AuthTokenResponse(
                accessToken,
                refreshTokenValue,
                "Bearer",
                jwtTokenProvider.getAccessExpirationMs(),
                welcomeEmailTriggered,
                welcomeEmailStatus,
                toProfile(user)
        );
    }

    private UserProfileResponse toProfile(User user) {
        return new UserProfileResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getFullName(),
                user.getPhone(),
                user.getRole(),
                user.isActive(),
                user.getCreatedAt()
        );
    }
}
