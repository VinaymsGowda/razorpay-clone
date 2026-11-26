package com.vinayms.razorpayclone.payment.dto.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Wire contracts of payment-service's {@code /internal/payments/settlements} API (used by settlement-service). */
public final class SettlementDtos {

    private SettlementDtos() {
    }

    public record ClaimRequest(
            @NotNull UUID settlementId,
            @NotNull UUID merchantId,
            @NotBlank String currency,
            @NotNull LocalDateTime cutoff
    ) {
    }

    public record ClaimedPayment(UUID paymentId, int amountUnits, String currency) {
    }

    public record SettleRequest(@NotNull List<UUID> paymentIds) {
    }

    /** {@code success=false} carries a non-retryable failure code, mirroring the monolith's payout checks. */
    public record SettleResult(boolean success, int settledCount, String failureCode, String failureReason) {

        public static SettleResult ok(int count) {
            return new SettleResult(true, count, null, null);
        }

        public static SettleResult failed(String code, String reason) {
            return new SettleResult(false, 0, code, reason);
        }
    }
}
