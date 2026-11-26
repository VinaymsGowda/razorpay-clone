package com.vinayms.razorpayclone.gateway.filter;

import com.vinayms.razorpayclone.gateway.apikey.ApiKeyVerifier;
import com.vinayms.razorpayclone.gateway.apikey.SlidingWindowRateLimiter;
import com.vinayms.razorpayclone.gateway.support.ErrorResponses;
import com.vinayms.razorpayclone.gateway.support.GatewayHeaders;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * {@code ApiKeyAuth} route filter: {@code Authorization: Basic base64(keyId:keySecret)}, verified via
 * merchant-service and rate limited per key. This replaces the monolith's ApiKeyAuthFilter.
 */
@Slf4j
@Component
public class ApiKeyAuthGatewayFilterFactory extends AbstractGatewayFilterFactory<Object> {

    private static final String BASIC = "Basic ";

    private final ApiKeyVerifier verifier;
    private final SlidingWindowRateLimiter rateLimiter;

    public ApiKeyAuthGatewayFilterFactory(ApiKeyVerifier verifier, SlidingWindowRateLimiter rateLimiter) {
        super(Object.class);
        this.verifier = verifier;
        this.rateLimiter = rateLimiter;
    }

    @Override
    public String name() {
        return "ApiKeyAuth";
    }

    /** Result of the verification step only. Kept separate so downstream errors are never mapped to 401/503. */
    private sealed interface Outcome {
        record Verified(ApiKeyVerifier.VerifiedKey key) implements Outcome { }
        record Invalid() implements Outcome { }
        record Unavailable() implements Outcome { }
    }

    @Override
    public GatewayFilter apply(Object config) {
        return (exchange, chain) -> {
            String[] credentials = decode(exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
            if (credentials == null) {
                return ErrorResponses.write(exchange, HttpStatus.UNAUTHORIZED, "Missing or malformed API key credentials");
            }
            String keyId = credentials[0];

            Mono<Outcome> verification = verifier.verify(keyId, credentials[1])
                    .<Outcome>map(Outcome.Verified::new)
                    .defaultIfEmpty(new Outcome.Invalid())
                    .onErrorResume(ex -> {
                        log.error("API-key verification failed for {}", keyId, ex);
                        return Mono.just(new Outcome.Unavailable());
                    });

            return verification.flatMap(outcome -> switch (outcome) {
                case Outcome.Invalid ignored ->
                        ErrorResponses.write(exchange, HttpStatus.UNAUTHORIZED, "Invalid API Key credentials");
                case Outcome.Unavailable ignored ->
                        ErrorResponses.write(exchange, HttpStatus.SERVICE_UNAVAILABLE, "Authentication service unavailable");
                case Outcome.Verified verified -> rateLimitAndForward(exchange, chain, verified.key());
            });
        };
    }

    private Mono<Void> rateLimitAndForward(ServerWebExchange exchange, GatewayFilterChain chain,
                                           ApiKeyVerifier.VerifiedKey key) {
        return rateLimiter.checkRequest(key.keyId()).flatMap(limit -> {
            if (!limit.allowed()) {
                exchange.getResponse().getHeaders().set("X-Allowed-Request-Per-Minute",
                        String.valueOf(limit.allowedRequestsPerMinute()));
                exchange.getResponse().getHeaders().set("X-Current-Request-Per-Minute",
                        String.valueOf(limit.currentRequestsPerMinute()));
                return ErrorResponses.write(exchange, HttpStatus.TOO_MANY_REQUESTS,
                        "You can make up to " + limit.allowedRequestsPerMinute()
                                + " requests per minute. Please try again after some time.");
            }
            var request = exchange.getRequest().mutate()
                    .headers(h -> {
                        h.set(GatewayHeaders.AUTH_TYPE, "API_KEY");
                        h.set(GatewayHeaders.MERCHANT_ID, key.merchantId().toString());
                        h.set(GatewayHeaders.KEY_ID, key.keyId());
                    })
                    .build();
            return chain.filter(exchange.mutate().request(request).build());
        });
    }

    private static String[] decode(String header) {
        if (header == null || !header.startsWith(BASIC)) {
            return null;
        }
        try {
            String decoded = new String(Base64.getDecoder().decode(header.substring(BASIC.length()).trim()),
                    StandardCharsets.UTF_8);
            int colon = decoded.indexOf(':');
            if (colon < 1) {
                return null;
            }
            return new String[]{decoded.substring(0, colon), decoded.substring(colon + 1)};
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
