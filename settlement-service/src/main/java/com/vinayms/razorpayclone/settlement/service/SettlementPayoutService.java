package com.vinayms.razorpayclone.settlement.service;

import com.vinayms.razorpayclone.common.enums.SettlementStatus;
import com.vinayms.razorpayclone.common.events.EventAggregateType;
import com.vinayms.razorpayclone.common.events.OutboxEventType;
import com.vinayms.razorpayclone.common.events.SettlementEventPayload;
import com.vinayms.razorpayclone.common.util.RandomizerUtil;
import com.vinayms.razorpayclone.messaging.outbox.OutboxService;
import com.vinayms.razorpayclone.settlement.client.MerchantClient;
import com.vinayms.razorpayclone.settlement.client.PaymentClient;
import com.vinayms.razorpayclone.settlement.entity.Settlement;
import com.vinayms.razorpayclone.settlement.entity.SettlementPayment;
import com.vinayms.razorpayclone.settlement.repository.SettlementPaymentRepository;
import com.vinayms.razorpayclone.settlement.repository.SettlementRepository;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Pays a PENDING settlement out. Merchant bank details and payment state now live in other
 * services and are reached via Feign. If either call fails, the attempt is a retryable failure on
 * the existing backoff schedule.
 * <p>
 * Order on success: payment-service settles the payments first (idempotent), then this
 * settlement is marked PROCESSED and its outbox event is written in the local transaction. If the
 * local commit fails after the remote settle, the next attempt re-runs the idempotent settle call.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SettlementPayoutService {

    private static final String MISSING_ACCOUNT = "MISSING_ACCOUNT";
    private static final String MERCHANT_SERVICE_UNAVAILABLE = "MERCHANT_SERVICE_UNAVAILABLE";
    private static final String PAYMENT_SERVICE_UNAVAILABLE = "PAYMENT_SERVICE_UNAVAILABLE";

    private final SettlementRepository settlementRepository;
    private final SettlementPaymentRepository settlementPaymentRepository;
    private final MerchantClient merchantClient;
    private final PaymentClient paymentClient;
    private final OutboxService outboxService;
    private final SettlementProperties settlementProperties;

    @Transactional
    public void process(UUID settlementId, PayoutDecision decision) {
        Settlement settlement = settlementRepository.lockDueById(
                settlementId, SettlementStatus.PENDING, LocalDateTime.now()).orElse(null);
        if (settlement == null) {
            return;
        }

        String merchantBankAccount;
        try {
            MerchantClient.SettlementAccount account = merchantClient.settlementAccount(settlement.getMerchantId());
            merchantBankAccount = account == null ? null : account.accountNumber();
        } catch (FeignException.NotFound ex) {
            merchantBankAccount = null;
        } catch (RuntimeException ex) {
            log.warn("merchant-service unavailable for settlement {}: {}", settlementId, ex.getMessage());
            fail(settlement, null, MERCHANT_SERVICE_UNAVAILABLE, "Could not load merchant settlement account", true);
            return;
        }
        if (isBlank(merchantBankAccount)) {
            fail(settlement, null, MISSING_ACCOUNT, "Merchant settlement bank account is missing", false);
            return;
        }

        if (decision.success()) {
            succeed(settlement, merchantBankAccount);
            return;
        }
        fail(settlement, merchantBankAccount, decision.failureCode(), decision.failureReason(), decision.retryable());
    }

    private void succeed(Settlement settlement, String merchantBankAccount) {
        List<UUID> paymentIds = paymentIds(settlement);

        PaymentClient.SettleResult result;
        try {
            result = paymentClient.settle(settlement.getId(), new PaymentClient.SettleRequest(paymentIds));
        } catch (RuntimeException ex) {
            log.warn("payment-service unavailable while settling {}: {}", settlement.getId(), ex.getMessage());
            fail(settlement, merchantBankAccount, PAYMENT_SERVICE_UNAVAILABLE, "Could not settle payments", true);
            return;
        }
        if (!result.success()) {
            fail(settlement, merchantBankAccount, result.failureCode(), result.failureReason(), false);
            return;
        }

        LocalDateTime processedAt = LocalDateTime.now();
        settlement.setStatus(SettlementStatus.PROCESSED);
        settlement.setProcessedAt(processedAt);
        settlement.setMerchantBankAccount(merchantBankAccount);
        settlement.setBankReference(bankReference());
        settlement.setNextRetryAt(null);
        settlement.setFailureCode(null);
        settlement.setFailureReason(null);

        recordEvent(settlement, OutboxEventType.SETTLEMENT_PROCESSED, paymentIds);
        log.info("Settlement {} processed with bank reference {}", settlement.getId(), settlement.getBankReference());
    }

    private void fail(Settlement settlement, String merchantBankAccount, String code, String reason, boolean retryable) {
        int attempts = settlement.getRetryCount() + 1;
        settlement.setRetryCount(attempts);
        settlement.setFailureCode(code);
        settlement.setFailureReason(reason);
        if (!isBlank(merchantBankAccount)) {
            settlement.setMerchantBankAccount(merchantBankAccount);
        }

        if (retryable && attempts < settlementProperties.getMaxRetries()) {
            settlement.setNextRetryAt(LocalDateTime.now().plus(backoffFor(attempts)));
            log.info("Settlement {} payout failed ({}), retry {} at {}",
                    settlement.getId(), code, attempts, settlement.getNextRetryAt());
            return;
        }

        // As in the monolith, payments of a FAILED settlement stay linked to it and are not re-settled.
        settlement.setStatus(SettlementStatus.FAILED);
        settlement.setFailedAt(LocalDateTime.now());
        settlement.setNextRetryAt(null);
        recordEvent(settlement, OutboxEventType.SETTLEMENT_FAILED, paymentIds(settlement));
        log.warn("Settlement {} marked FAILED ({}): {}", settlement.getId(), code, reason);
    }

    private List<UUID> paymentIds(Settlement settlement) {
        return settlementPaymentRepository.findByIdSettlementId(settlement.getId()).stream()
                .map(SettlementPayment::getId)
                .map(id -> id.getPaymentId())
                .toList();
    }

    private void recordEvent(Settlement settlement, OutboxEventType eventType, List<UUID> paymentIds) {
        outboxService.record(
                EventAggregateType.SETTLEMENT,
                settlement.getId(),
                eventType.name(),
                new SettlementEventPayload(
                        settlement.getId(),
                        settlement.getMerchantId(),
                        settlement.getGrossAmount(),
                        settlement.getFeeAmount(),
                        settlement.getGstAmount(),
                        settlement.getNetAmount(),
                        settlement.getStatus(),
                        settlement.getBankReference(),
                        settlement.getFailureCode(),
                        settlement.getFailureReason(),
                        settlement.getProcessedAt(),
                        paymentIds
                )
        );
    }

    private Duration backoffFor(int attempts) {
        List<Integer> schedule = settlementProperties.getBackoffSeconds();
        if (schedule == null || schedule.isEmpty()) {
            return Duration.ofMinutes(5);
        }
        int index = Math.min(attempts - 1, schedule.size() - 1);
        return Duration.ofSeconds(schedule.get(index));
    }

    private String bankReference() {
        return "STL" + RandomizerUtil.randomBase64(15);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
