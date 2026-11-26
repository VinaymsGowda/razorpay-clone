package com.vinayms.razorpayclone.merchant.dto.internal;

import jakarta.validation.constraints.NotBlank;

public record ApiKeyVerifyRequest(@NotBlank String keyId, @NotBlank String keySecret) {
}
