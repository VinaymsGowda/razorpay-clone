package com.vinayms.razorpayclone.gateway.filter;

import com.vinayms.razorpayclone.gateway.config.GatewaySecurityProperties;
import com.vinayms.razorpayclone.gateway.support.ErrorResponses;
import com.vinayms.razorpayclone.gateway.support.GatewayHeaders;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * {@code JwtAuth} route filter. Validates the dashboard JWT issued by merchant-service (same claims
 * and HMAC key as the monolith's JwtUtil) and forwards the merchant id and role to the service.
 */
@Slf4j
@Component
public class JwtAuthGatewayFilterFactory extends AbstractGatewayFilterFactory<Object> {

    private static final String BEARER = "Bearer ";

    private final SecretKey secretKey;

    public JwtAuthGatewayFilterFactory(GatewaySecurityProperties properties) {
        super(Object.class);
        this.secretKey = Keys.hmacShaKeyFor(properties.jwtSecret().getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public String name() {
        return "JwtAuth";
    }

    @Override
    public GatewayFilter apply(Object config) {
        return (exchange, chain) -> {
            String header = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
            if (header == null || !header.startsWith(BEARER)) {
                return ErrorResponses.write(exchange, HttpStatus.UNAUTHORIZED, "Missing bearer token");
            }
            Claims claims;
            UUID merchantId;
            try {
                claims = Jwts.parser().verifyWith(secretKey).build()
                        .parseSignedClaims(header.substring(BEARER.length()).trim())
                        .getPayload();
                merchantId = UUID.fromString(String.valueOf(claims.get("merchantId")));
            } catch (JwtException | IllegalArgumentException ex) {
                log.debug("Rejected JWT: {}", ex.getMessage());
                return ErrorResponses.write(exchange, HttpStatus.UNAUTHORIZED, ex.getMessage());
            }
            Object role = claims.get("role");
            var request = exchange.getRequest().mutate()
                    .headers(h -> {
                        h.set(GatewayHeaders.AUTH_TYPE, "JWT");
                        h.set(GatewayHeaders.MERCHANT_ID, merchantId.toString());
                        if (role != null) {
                            h.set(GatewayHeaders.USER_ROLE, role.toString());
                        }
                    })
                    .build();
            return chain.filter(exchange.mutate().request(request).build());
        };
    }
}
