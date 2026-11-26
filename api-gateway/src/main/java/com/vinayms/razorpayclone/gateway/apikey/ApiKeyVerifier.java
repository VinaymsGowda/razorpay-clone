package com.vinayms.razorpayclone.gateway.apikey;

import com.vinayms.razorpayclone.gateway.config.GatewaySecurityProperties;
import com.vinayms.razorpayclone.gateway.support.GatewayHeaders;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

/**
 * Verifies {@code keyId:keySecret} with merchant-service ({@code POST /internal/api-keys/verify}).
 * Successful results are cached in the Redis hash {@code gw:apikey:<keyId>} (field = SHA-256 of the
 * secret, so the secret itself is never stored). merchant-service deletes that hash when a key is
 * revoked or rotated.
 */
@Slf4j
@Component
public class ApiKeyVerifier {

    static final String CACHE_PREFIX = "gw:apikey:";

    private final WebClient merchantClient;
    private final ReactiveStringRedisTemplate redis;
    private final GatewaySecurityProperties properties;

    public ApiKeyVerifier(WebClient.Builder loadBalancedWebClientBuilder, ReactiveStringRedisTemplate redis,
                          GatewaySecurityProperties properties) {
        this.merchantClient = loadBalancedWebClientBuilder.baseUrl("http://merchant-service").build();
        this.redis = redis;
        this.properties = properties;
    }

    public record VerifiedKey(UUID merchantId, String keyId) {
    }

    /** Emits the verified key, or completes empty when the credentials are invalid. */
    public Mono<VerifiedKey> verify(String keyId, String keySecret) {
        String cacheKey = CACHE_PREFIX + keyId;
        String field = sha256(keySecret);
        return redis.<String, String>opsForHash().get(cacheKey, field)
                .map(merchantId -> new VerifiedKey(UUID.fromString(merchantId), keyId))
                .onErrorResume(ex -> {
                    log.warn("Redis unavailable for API-key cache lookup: {}", ex.getMessage());
                    return Mono.empty();
                })
                .switchIfEmpty(Mono.defer(() -> verifyRemotely(keyId, keySecret)
                        .flatMap(verified -> cache(cacheKey, field, verified).thenReturn(verified))));
    }

    private Mono<VerifiedKey> verifyRemotely(String keyId, String keySecret) {
        return merchantClient.post()
                .uri("/internal/api-keys/verify")
                .contentType(MediaType.APPLICATION_JSON)
                .header(GatewayHeaders.INTERNAL_TOKEN, properties.internalToken())
                .bodyValue(Map.of("keyId", keyId, "keySecret", keySecret))
                .retrieve()
                .bodyToMono(VerifyResponse.class)
                .map(r -> new VerifiedKey(r.merchantId(), r.keyId()))
                .onErrorResume(org.springframework.web.reactive.function.client.WebClientResponseException.class, ex -> {
                    if (ex.getStatusCode().is4xxClientError()) {
                        return Mono.empty();
                    }
                    return Mono.error(ex);
                });
    }

    private Mono<Boolean> cache(String cacheKey, String field, VerifiedKey verified) {
        return redis.<String, String>opsForHash().put(cacheKey, field, verified.merchantId().toString())
                .then(redis.expire(cacheKey, Duration.ofSeconds(properties.apiKeyCacheTtlSeconds())))
                .onErrorResume(ex -> {
                    log.warn("Could not cache API-key verification: {}", ex.getMessage());
                    return Mono.just(false);
                });
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    record VerifyResponse(UUID merchantId, String keyId, String environment) {
    }
}
