package com.cravedash.auth.dto;

import com.cravedash.auth.entity.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank(message = "Username is required")
            @Size(min = 3, max = 50, message = "Username must be between 3 and 50 characters")
            String username,

            @NotBlank(message = "Email is required")
            @Email(message = "Email must be valid")
            String email,

            @NotBlank(message = "Password is required")
            @Size(min = 6, max = 100, message = "Password must be at least 6 characters")
            String password,

            @NotBlank(message = "Full name is required")
            String fullName,

            String phone,

            Role role
    ) {
    }

    public record LoginRequest(
            @NotBlank(message = "Username or email is required")
            String usernameOrEmail,

            @NotBlank(message = "Password is required")
            String password
    ) {
    }

    public record RefreshRequest(
            @NotBlank(message = "Refresh token is required")
            String refreshToken
    ) {
    }

    public record UserProfileResponse(
            Long id,
            String username,
            String email,
            String fullName,
            String phone,
            Role role,
            boolean active,
            Instant createdAt
    ) {
    }

    public record AuthTokenResponse(
            String accessToken,
            String refreshToken,
            String tokenType,
            long expiresInMs,
            boolean welcomeEmailTriggered,
            String welcomeEmailStatus,
            UserProfileResponse user
    ) {
    }

    public record TokenValidationResponse(
            boolean valid,
            Long userId,
            String username,
            String email,
            String role
    ) {
    }

    public record UserStatusRequest(
            boolean active
    ) {
    }
}
