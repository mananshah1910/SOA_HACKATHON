package com.cravedash.common.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JwtTokenProviderTest {

    private static final String SECRET = "CraveDashUnitTestSecretKeyWithAtLeast32BytesLength!";

    @Test
    void shouldGenerateAndValidateAccessTokenWithClaims() {
        JwtTokenProvider provider = new JwtTokenProvider(SECRET, 60_000, 120_000);
        String token = provider.generateAccessToken(42L, "customer1", "customer1@cravedash.com", "CUSTOMER");

        assertTrue(provider.validateToken(token));
        assertEquals(42L, provider.getUserId(token));
        assertEquals("customer1", provider.getUsername(token));
        assertEquals("customer1@cravedash.com", provider.getEmail(token));
        assertEquals("CUSTOMER", provider.getRole(token));
    }

    @Test
    void shouldRejectTamperedOrExpiredTokens() {
        JwtTokenProvider provider = new JwtTokenProvider(SECRET, -1000, 60_000);
        String expired = provider.generateAccessToken(1L, "user", "u@test.com", "CUSTOMER");

        assertFalse(provider.validateToken(expired));
        assertFalse(provider.validateToken("not.a.valid.jwt"));
    }

    @Test
    void shouldRejectTooShortSecret() {
        assertThrows(IllegalArgumentException.class, () -> new JwtTokenProvider("short", 1000, 2000));
    }
}
