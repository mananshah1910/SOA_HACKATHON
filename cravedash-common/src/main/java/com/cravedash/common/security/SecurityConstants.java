package com.cravedash.common.security;

public final class SecurityConstants {
    public static final String AUTH_HEADER = "Authorization";
    public static final String BEARER_PREFIX = "Bearer ";
    public static final String HEADER_USER_ID = "X-Auth-User-Id";
    public static final String HEADER_USERNAME = "X-Auth-Username";
    public static final String HEADER_ROLE = "X-Auth-Role";
    public static final String HEADER_EMAIL = "X-Auth-Email";

    public static final String ROLE_CUSTOMER = "CUSTOMER";
    public static final String ROLE_RESTAURANT_OWNER = "RESTAURANT_OWNER";
    public static final String ROLE_DELIVERY_AGENT = "DELIVERY_AGENT";
    public static final String ROLE_ADMIN = "ADMIN";

    private SecurityConstants() {
    }
}
