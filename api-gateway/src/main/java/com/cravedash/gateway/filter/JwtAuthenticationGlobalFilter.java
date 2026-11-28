package com.cravedash.gateway.filter;

import com.cravedash.common.dto.ApiResponse;
import com.cravedash.common.security.JwtTokenProvider;
import com.cravedash.common.security.SecurityConstants;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Component
public class JwtAuthenticationGlobalFilter implements GlobalFilter, Ordered {

    private static final List<String> PUBLIC_PATH_PREFIXES = List.of(
            "/api/auth/register",
            "/api/auth/login",
            "/api/auth/refresh",
            "/api/auth/validate",
            "/actuator/health",
            "/actuator/info",
            "/fallback/"
    );

    private final JwtTokenProvider jwtTokenProvider;
    private final ObjectMapper objectMapper;

    public JwtAuthenticationGlobalFilter(JwtTokenProvider jwtTokenProvider, ObjectMapper objectMapper) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();
        HttpMethod method = request.getMethod();

        if (HttpMethod.OPTIONS.equals(method) || isPublicEndpoint(path, method)) {
            return chain.filter(exchange);
        }

        String authHeader = request.getHeaders().getFirst(SecurityConstants.AUTH_HEADER);
        if (authHeader == null || !authHeader.startsWith(SecurityConstants.BEARER_PREFIX)) {
            return unauthorized(exchange, "Missing or malformed Authorization header. Expected 'Bearer <token>'.");
        }

        String token = authHeader.substring(SecurityConstants.BEARER_PREFIX.length()).trim();
        if (!jwtTokenProvider.validateToken(token)) {
            return unauthorized(exchange, "Invalid or expired JWT token.");
        }

        Claims claims = jwtTokenProvider.parseClaims(token);
        Object userIdObj = claims.get(JwtTokenProvider.CLAIM_USER_ID);
        Object roleObj = claims.get(JwtTokenProvider.CLAIM_ROLE);
        Object emailObj = claims.get(JwtTokenProvider.CLAIM_EMAIL);

        ServerHttpRequest mutatedRequest = request.mutate()
                .header(SecurityConstants.HEADER_USERNAME, claims.getSubject() != null ? claims.getSubject() : "")
                .header(SecurityConstants.HEADER_USER_ID, userIdObj != null ? userIdObj.toString() : "")
                .header(SecurityConstants.HEADER_ROLE, roleObj != null ? roleObj.toString() : "")
                .header(SecurityConstants.HEADER_EMAIL, emailObj != null ? emailObj.toString() : "")
                .build();

        return chain.filter(exchange.mutate().request(mutatedRequest).build());
    }

    private boolean isPublicEndpoint(String path, HttpMethod method) {
        for (String prefix : PUBLIC_PATH_PREFIXES) {
            if (path.startsWith(prefix)) {
                return true;
            }
        }
        // Public read-only access for browsing restaurants and digital menus
        if (HttpMethod.GET.equals(method) && path.startsWith("/api/restaurants")) {
            return true;
        }
        return false;
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange, String message) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(ApiResponse.error(message));
        } catch (JsonProcessingException e) {
            bytes = ("{\"success\":false,\"message\":\"" + message + "\"}").getBytes(StandardCharsets.UTF_8);
        }

        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        return -100;
    }
}
