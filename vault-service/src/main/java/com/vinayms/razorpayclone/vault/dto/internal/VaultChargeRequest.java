package com.vinayms.razorpayclone.vault.dto.internal;

import com.vinayms.razorpayclone.common.entity.Money;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.Map;
import java.util.UUID;

/** Request from payment-service to charge a tokenized card. */
public record VaultChargeRequest(
        @NotNull UUID paymentId,
        @NotBlank String token,
        @NotNull Money amount,
        Map<String, Object> methodDetails
) {
}
