package com.vinayms.razorpayclone.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param internalToken              shared secret forwarded as X-Internal-Token so services trust the identity headers
 * @param jwtSecret                  HMAC key used by merchant-service to sign dashboard JWTs
 * @param apiKeyCacheTtlSeconds      how long a successful API-key verification is cached in Redis
 * @param rateLimitRequestsPerMinute per-API-key sliding-window limit
 */
@ConfigurationProperties(prefix = "gateway.security")
public record GatewaySecurityProperties(
        String internalToken,
        String jwtSecret,
        long apiKeyCacheTtlSeconds,
        int rateLimitRequestsPerMinute
) {
}
