package com.vinayms.razorpayclone.webhook.repository;

import com.vinayms.razorpayclone.webhook.entity.MerchantWebhookConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MerchantWebhookConfigRepository extends JpaRepository<MerchantWebhookConfig, UUID> {
    List<MerchantWebhookConfig> findByMerchantIdOrderByCreatedAtDesc(UUID merchantId);
    Optional<MerchantWebhookConfig> findByIdAndMerchantId(UUID id, UUID merchantId);
    List<MerchantWebhookConfig> findByMerchantIdAndIsActiveTrue(UUID merchantId);
}
