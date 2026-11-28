package com.cravedash.gateway.config;

import com.cravedash.common.security.JwtTokenProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
public class GatewayConfig {

    @Bean
    public JwtTokenProvider jwtTokenProvider(
            @Value("${cravedash.jwt.secret}") String secret,
            @Value("${cravedash.jwt.access-expiration-ms:86400000}") long accessExpirationMs,
            @Value("${cravedash.jwt.refresh-expiration-ms:604800000}") long refreshExpirationMs) {
        return new JwtTokenProvider(secret, accessExpirationMs, refreshExpirationMs);
    }

    @Bean
    public CorsWebFilter corsWebFilter() {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOriginPatterns(List.of("*"));
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("*"));
        cors.setExposedHeaders(List.of("Authorization", "X-Handled-By-Instance", "X-Gateway-Route"));
        cors.setAllowCredentials(true);
        cors.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return new CorsWebFilter(source);
    }
}
