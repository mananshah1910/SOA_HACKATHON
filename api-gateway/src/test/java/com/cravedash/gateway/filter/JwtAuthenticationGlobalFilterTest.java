package com.cravedash.gateway.filter;

import com.cravedash.common.security.JwtTokenProvider;
import com.cravedash.common.security.SecurityConstants;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class JwtAuthenticationGlobalFilterTest {

    private JwtTokenProvider tokenProvider;
    private JwtAuthenticationGlobalFilter filter;

    @BeforeEach
    void setUp() {
        tokenProvider = new JwtTokenProvider(
                "CraveDashSuperSecretSigningKeyForJWTAuthentication2026!", 60_000, 120_000);
        ObjectMapper mapper = new ObjectMapper();
        mapper.findAndRegisterModules();
        filter = new JwtAuthenticationGlobalFilter(tokenProvider, mapper);
    }

    @Test
    void shouldAllowPublicAuthAndGetRestaurantRoutesWithoutJwt() {
        AtomicReference<Boolean> called = new AtomicReference<>(false);
        GatewayFilterChain chain = exchange -> {
            called.set(true);
            return Mono.empty();
        };

        filter.filter(MockServerWebExchange.from(MockServerHttpRequest.post("/api/auth/login").build()), chain).block();
        assertTrue(called.get());

        called.set(false);
        filter.filter(MockServerWebExchange.from(MockServerHttpRequest.get("/api/restaurants/1/menu").build()), chain).block();
        assertTrue(called.get());
    }

    @Test
    void shouldRejectProtectedOrderRouteWithoutJwt() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/orders").build());
        GatewayFilterChain chain = ex -> Mono.empty();

        filter.filter(exchange, chain).block();
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    @Test
    void shouldForwardIdentityHeadersForValidJwt() {
        String token = tokenProvider.generateAccessToken(10L, "customer1", "c1@cravedash.com", "CUSTOMER");
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/orders")
                        .header(SecurityConstants.AUTH_HEADER, SecurityConstants.BEARER_PREFIX + token)
                        .build());

        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            forwarded.set(ex);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();
        assertNotNull(forwarded.get());
        var headers = forwarded.get().getRequest().getHeaders();
        assertEquals("customer1", headers.getFirst(SecurityConstants.HEADER_USERNAME));
        assertEquals("10", headers.getFirst(SecurityConstants.HEADER_USER_ID));
        assertEquals("CUSTOMER", headers.getFirst(SecurityConstants.HEADER_ROLE));
    }
}
