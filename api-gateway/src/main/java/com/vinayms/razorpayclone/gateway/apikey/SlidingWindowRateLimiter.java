package com.vinayms.razorpayclone.gateway.apikey;

import com.vinayms.razorpayclone.gateway.config.GatewaySecurityProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Reactive port of the monolith's per-API-key sliding-window limiter (same Lua script and Redis
 * key layout). It fails open if Redis is unreachable, so a cache outage doesn't take the API down.
 */
@Slf4j
@Component
public class SlidingWindowRateLimiter {

    private static final String KEY_PREFIX = "api-key:rate-limit:";
    private static final long WINDOW_MILLIS = Duration.ofMinutes(1).toMillis();

    private static final RedisScript<Long> RATE_LIMIT_SCRIPT = RedisScript.of("""
            local now = tonumber(ARGV[1])
            local window = tonumber(ARGV[2])
            local limit = tonumber(ARGV[3])
            local member = ARGV[4]

            redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', now - window)
            local currentCount = redis.call('ZCARD', KEYS[1])

            if currentCount >= limit then
                redis.call('EXPIRE', KEYS[1], math.ceil(window / 1000))
                return -currentCount
            end

            redis.call('ZADD', KEYS[1], now, member)
            currentCount = currentCount + 1
            redis.call('EXPIRE', KEYS[1], math.ceil(window / 1000))
            return currentCount
            """, Long.class);

    private final ReactiveStringRedisTemplate redis;
    private final int requestsPerMinute;

    public SlidingWindowRateLimiter(ReactiveStringRedisTemplate redis, GatewaySecurityProperties properties) {
        this.redis = redis;
        this.requestsPerMinute = properties.rateLimitRequestsPerMinute();
    }

    public record RateLimitResult(boolean allowed, int allowedRequestsPerMinute, int currentRequestsPerMinute) {
    }

    public Mono<RateLimitResult> checkRequest(String keyId) {
        if (requestsPerMinute <= 0) {
            return Mono.just(new RateLimitResult(false, requestsPerMinute, 0));
        }
        long now = System.currentTimeMillis();
        return redis.execute(RATE_LIMIT_SCRIPT,
                        List.of(KEY_PREFIX + keyId),
                        List.of(String.valueOf(now), String.valueOf(WINDOW_MILLIS),
                                String.valueOf(requestsPerMinute), UUID.randomUUID().toString()))
                .next()
                .map(result -> new RateLimitResult(result >= 0, requestsPerMinute, Math.toIntExact(Math.abs(result))))
                .onErrorResume(ex -> {
                    log.warn("Rate limiter unavailable, allowing request: {}", ex.getMessage());
                    return Mono.just(new RateLimitResult(true, requestsPerMinute, 0));
                })
                .defaultIfEmpty(new RateLimitResult(true, requestsPerMinute, 0));
    }
}
