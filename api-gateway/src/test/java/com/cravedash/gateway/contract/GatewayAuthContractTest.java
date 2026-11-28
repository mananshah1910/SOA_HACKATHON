package com.cravedash.gateway.contract;

import com.cravedash.common.security.JwtTokenProvider;
import com.cravedash.common.security.SecurityConstants;
import com.cravedash.gateway.filter.JwtAuthenticationGlobalFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Consumer Contract Test: API-GATEWAY consuming AUTH-SERVICE JWT Contract")
class GatewayAuthContractTest {

    @Test
    void shouldHonorAuthServiceJwtClaimsAndDownstreamHeaderContract() {
        JwtTokenProvider authProducer = new JwtTokenProvider(
                "CraveDashSuperSecretSigningKeyForJWTAuthentication2026!", 86_400_000L, 604_800_000L);
        String jwtFromAuthService = authProducer.generateAccessToken(
                7L, "owner1", "owner1@cravedash.com", SecurityConstants.ROLE_RESTAURANT_OWNER);

        ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
        JwtAuthenticationGlobalFilter gatewayConsumer = new JwtAuthenticationGlobalFilter(authProducer, mapper);

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/restaurants")
                        .header(SecurityConstants.AUTH_HEADER, SecurityConstants.BEARER_PREFIX + jwtFromAuthService)
                        .build());

        AtomicReference<ServerWebExchange> downstreamExchange = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            downstreamExchange.set(ex);
            return Mono.empty();
        };

        gatewayConsumer.filter(exchange, chain).block();

        assertNotNull(downstreamExchange.get(), "Gateway must forward valid AUTH-SERVICE JWT");
        var headers = downstreamExchange.get().getRequest().getHeaders();
        assertEquals("7", headers.getFirst(SecurityConstants.HEADER_USER_ID));
        assertEquals("owner1", headers.getFirst(SecurityConstants.HEADER_USERNAME));
        assertEquals("owner1@cravedash.com", headers.getFirst(SecurityConstants.HEADER_EMAIL));
        assertEquals("RESTAURANT_OWNER", headers.getFirst(SecurityConstants.HEADER_ROLE));
    }
}
