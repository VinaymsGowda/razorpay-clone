package com.vinayms.razorpayclone.settlement.service;

import com.vinayms.razorpayclone.common.entity.Money;
import com.vinayms.razorpayclone.common.enums.SettlementStatus;
import com.vinayms.razorpayclone.settlement.client.PaymentClient;
import com.vinayms.razorpayclone.settlement.entity.Settlement;
import com.vinayms.razorpayclone.settlement.entity.SettlementPayment;
import com.vinayms.razorpayclone.settlement.entity.SettlementPaymentId;
import com.vinayms.razorpayclone.settlement.repository.SettlementPaymentRepository;
import com.vinayms.razorpayclone.settlement.repository.SettlementRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Creates a PENDING settlement for one merchant/currency. The payments live in payment-service, so
 * they are claimed remotely (stamped with this settlement's id). If the local transaction does not
 * commit, the claim is released so the payments can be picked up again on the next run.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SettlementService {

    private final PaymentClient paymentClient;
    private final SettlementRepository settlementRepository;
    private final SettlementPaymentRepository settlementPaymentRepository;
    private final SettlementCalculator settlementCalculator;
    private final SettlementProperties settlementProperties;

    @Transactional
    public void createForMerchant(UUID merchantId, String currency, LocalDateTime cutoff) {
        Money zero = new Money(0, currency);
        // persist() assigns the UUID immediately; the INSERT is deferred until commit, so the
        // amounts set below are what gets written.
        Settlement settlement = settlementRepository.save(Settlement.builder()
                .merchantId(merchantId)
                .grossAmount(zero)
                .refundAmount(zero)
                .feeAmount(zero)
                .gstAmount(zero)
                .netAmount(zero)
                .status(SettlementStatus.PENDING)
                .retryCount(0)
                .build());
        UUID settlementId = settlement.getId();
        releaseClaimOnRollback(settlementId);

        List<PaymentClient.ClaimedPayment> payments = paymentClient.claim(
                new PaymentClient.ClaimRequest(settlementId, merchantId, currency, cutoff));
        if (payments.isEmpty()) {
            TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return;
        }

        long gross = payments.stream().mapToLong(PaymentClient.ClaimedPayment::amountUnits).sum();
        SettlementCalculator.SettlementAmounts amounts = settlementCalculator.calculate(
                (int) gross,
                0,
                settlementProperties.getFeePercent(),
                settlementProperties.getGstPercent());

        settlement.setGrossAmount(new Money(amounts.grossUnits(), currency));
        settlement.setRefundAmount(new Money(amounts.refundUnits(), currency));
        settlement.setFeeAmount(new Money(amounts.feeUnits(), currency));
        settlement.setGstAmount(new Money(amounts.gstUnits(), currency));
        settlement.setNetAmount(new Money(amounts.netUnits(), currency));

        for (PaymentClient.ClaimedPayment payment : payments) {
            SettlementPayment link = new SettlementPayment();
            link.setId(new SettlementPaymentId(settlementId, payment.paymentId()));
            link.setSettlement(settlement);
            link.setAmountUnits(payment.amountUnits());
            settlementPaymentRepository.save(link);
        }
        log.info("Created pending settlement {} for merchant {} covering {} payments, net {}",
                settlementId, merchantId, payments.size(), amounts.netUnits());
    }

    private void releaseClaimOnRollback(UUID settlementId) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) {
                    return;
                }
                try {
                    paymentClient.release(settlementId);
                } catch (RuntimeException ex) {
                    // Payments stay stamped with a settlement id that doesn't exist here; needs manual release.
                    log.error("Could not release payments claimed by rolled-back settlement {}", settlementId, ex);
                }
            }
        });
    }
}
