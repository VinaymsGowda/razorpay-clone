package com.vinayms.razorpayclone.vault.dto.internal;

import com.vinayms.razorpayclone.vault.processor.dto.PaymentProcessorResponse;

/**
 * Flat wire form of {@link PaymentProcessorResponse} (a sealed interface doesn't serialize
 * cleanly across services).
 */
public record VaultChargeResponse(
        Status status,
        String processorRef,
        String bankReference,
        String errorCode,
        String errorDescription
) {
    public enum Status { PENDING, SUCCESS, FAILED }

    public static VaultChargeResponse from(PaymentProcessorResponse response) {
        return switch (response) {
            case PaymentProcessorResponse.Pending p -> new VaultChargeResponse(Status.PENDING, p.processorRef(), null, null, null);
            case PaymentProcessorResponse.Success s -> new VaultChargeResponse(Status.SUCCESS, s.processorRef(), s.bankReference(), null, null);
            case PaymentProcessorResponse.Failed f -> new VaultChargeResponse(Status.FAILED, null, null, f.errorCode(), f.errorDescription());
        };
    }
}
