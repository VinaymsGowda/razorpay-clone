package com.vinayms.razorpayclone.merchant.service;

import com.vinayms.razorpayclone.common.exceptions.BadRequestException;
import com.vinayms.razorpayclone.common.exceptions.ResourceNotFoundException;
import com.vinayms.razorpayclone.merchant.cache.ApiKeyCache;
import com.vinayms.razorpayclone.merchant.cache.RedisService;
import com.vinayms.razorpayclone.merchant.dto.internal.ApiKeyVerifyResponse;
import com.vinayms.razorpayclone.merchant.entity.ApiKey;
import com.vinayms.razorpayclone.merchant.repository.ApiKeyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Credential check formerly done by the monolith's ApiKeyAuthFilter. Called by the api-gateway via
 * {@code POST /internal/api-keys/verify}; rate limiting now happens in the gateway.
 */
@Service
@RequiredArgsConstructor
public class ApiKeyVerificationService {

    private static final String CACHE_PREFIX = "apiKey:";
    private static final int CACHE_TTL_SECONDS = 300;

    private final ApiKeyRepository apiKeyRepository;
    private final PasswordEncoder passwordEncoder;
    private final RedisService redisService;

    @Transactional(readOnly = true)
    public ApiKeyVerifyResponse verify(String keyId, String keySecret) {
        String cacheKey = CACHE_PREFIX + keyId;
        Optional<ApiKeyCache> cached = redisService.get(cacheKey, ApiKeyCache.class);

        ApiKeyCache apiKey;
        if (cached.isEmpty()) {
            ApiKey persisted = apiKeyRepository.findByKeyId(keyId)
                    .orElseThrow(() -> new ResourceNotFoundException("Key id not found"));
            apiKey = ApiKeyCache.builder()
                    .id(persisted.getId())
                    .merchantId(persisted.getMerchant().getId())
                    .keyId(persisted.getKeyId())
                    .keySecretHash(persisted.getKeySecretHash())
                    .webhookSecretHash(persisted.getWebhookSecretHash())
                    .environment(persisted.getEnvironment())
                    .enabled(persisted.getEnabled())
                    .lastUsedAt(persisted.getLastUsedAt())
                    .rotatedAt(persisted.getRotatedAt())
                    .gracePeriodExpiresAt(persisted.getGracePeriodExpiresAt())
                    .prevKeySecretHash(persisted.getPrevKeySecretHash())
                    .build();
            redisService.set(cacheKey, apiKey, CACHE_TTL_SECONDS);
        } else {
            apiKey = cached.get();
        }

        if (Boolean.FALSE.equals(apiKey.getEnabled()) || !isApiKeyValid(apiKey, keySecret)) {
            throw new BadRequestException("Invalid API Key credentials");
        }
        return new ApiKeyVerifyResponse(apiKey.getMerchantId(), apiKey.getKeyId(), apiKey.getEnvironment());
    }

    private boolean isApiKeyValid(ApiKeyCache apiKey, String keySecret) {
        if (passwordEncoder.matches(keySecret, apiKey.getKeySecretHash())) {
            return true;
        }
        return apiKey.getPrevKeySecretHash() != null
                && passwordEncoder.matches(keySecret, apiKey.getPrevKeySecretHash())
                && apiKey.getGracePeriodExpiresAt() != null
                && LocalDateTime.now().isBefore(apiKey.getGracePeriodExpiresAt());
    }
}
