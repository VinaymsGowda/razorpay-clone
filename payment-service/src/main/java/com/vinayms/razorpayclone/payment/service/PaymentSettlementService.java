package com.vinayms.razorpayclone.payment.service;

import com.vinayms.razorpayclone.common.enums.PaymentStatus;
import com.vinayms.razorpayclone.payment.dto.internal.SettlementDtos.ClaimRequest;
import com.vinayms.razorpayclone.payment.dto.internal.SettlementDtos.ClaimedPayment;
import com.vinayms.razorpayclone.payment.dto.internal.SettlementDtos.SettleResult;
import com.vinayms.razorpayclone.payment.entity.Payment;
import com.vinayms.razorpayclone.payment.enums.PaymentEvent;
import com.vinayms.razorpayclone.payment.repository.PaymentRepository;
import com.vinayms.razorpayclone.payment.repository.SettleablePaymentGroup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Payment-side half of the settlement flow. In the monolith, settlement code read and updated
 * payments directly; now settlement-service drives these idempotent steps over HTTP:
 * <ol>
 *   <li>{@link #settleableGroups} - which merchant/currency pairs have captured, unclaimed payments</li>
 *   <li>{@link #claim} - stamp those payments with the settlement id</li>
 *   <li>{@link #settle} - after a successful payout, transition them CAPTURED -> SETTLED</li>
 *   <li>{@link #release} - un-claim payments of a settlement that was abandoned or failed</li>
 * </ol>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentSettlementService {

    private final PaymentRepository paymentRepository;
    private final PaymentTransitionService paymentTransitionService;

    @Transactional(readOnly = true)
    public List<SettleablePaymentGroup> settleableGroups(LocalDateTime cutoff) {
        return paymentRepository.findSettleableGroups(PaymentStatus.CAPTURED, cutoff);
    }

    /** Idempotent per settlement id: a retried claim returns the payments already claimed. */
    @Transactional
    public List<ClaimedPayment> claim(ClaimRequest request) {
        List<Payment> payments = paymentRepository.findBySettlementId(request.settlementId());
        if (payments.isEmpty()) {
            payments = paymentRepository.findSettleablePaymentsForUpdate(
                    request.merchantId(), request.currency(), PaymentStatus.CAPTURED, request.cutoff());
            payments.forEach(p -> p.setSettlementId(request.settlementId()));
            log.info("Claimed {} payments for settlement {}", payments.size(), request.settlementId());
        }
        return payments.stream()
                .map(p -> new ClaimedPayment(p.getId(), p.getAmount().getAmountUnits(), p.getAmount().getCurrency()))
                .toList();
    }

    /**
     * All-or-nothing: either every expected payment is CAPTURED (or already SETTLED from an earlier
     * retry) and gets settled, or nothing changes and a failure code is returned.
     */
    @Transactional
    public SettleResult settle(UUID settlementId, List<UUID> expectedPaymentIds) {
        List<Payment> payments = paymentRepository.findBySettlementId(settlementId);
        Set<UUID> claimed = new HashSet<>();
        payments.forEach(p -> claimed.add(p.getId()));
        if (!claimed.equals(new HashSet<>(expectedPaymentIds))) {
            return SettleResult.failed("PAYMENT_MISSING",
                    "Payments claimed by settlement " + settlementId + " do not match the settlement's payments");
        }
        for (Payment payment : payments) {
            if (payment.getStatus() != PaymentStatus.CAPTURED && payment.getStatus() != PaymentStatus.SETTLED) {
                return SettleResult.failed("PAYMENT_NOT_CAPTURED",
                        "Payment " + payment.getId() + " is " + payment.getStatus());
            }
        }
        int settled = 0;
        for (Payment payment : payments) {
            if (payment.getStatus() == PaymentStatus.CAPTURED) {
                paymentTransitionService.createTransition(payment, PaymentEvent.SETTLE);
                settled++;
            }
        }
        log.info("Settlement {}: {} payments moved to SETTLED ({} already settled)",
                settlementId, settled, payments.size() - settled);
        return SettleResult.ok(payments.size());
    }

    @Transactional
    public int release(UUID settlementId) {
        int released = 0;
        for (Payment payment : paymentRepository.findBySettlementId(settlementId)) {
            if (payment.getStatus() != PaymentStatus.SETTLED) {
                payment.setSettlementId(null);
                released++;
            }
        }
        log.info("Released {} payments from settlement {}", released, settlementId);
        return released;
    }
}
