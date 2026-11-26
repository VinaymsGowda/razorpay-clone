package com.vinayms.razorpayclone.payment.repository;

import com.vinayms.razorpayclone.common.enums.PaymentStatus;
import com.vinayms.razorpayclone.payment.entity.Payment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    List<Payment> findByOrder_Id(UUID orderId);

    Optional<Payment> findByIdAndMerchantId(UUID paymentId, UUID merchantId);

    List<Payment> findByStatusAndCreatedAtBefore(PaymentStatus paymentStatus, LocalDateTime globalWindow);

    Optional<Payment> findByIdAndStatus(UUID paymentId, PaymentStatus paymentStatus);

    List<Payment> findBySettlementId(UUID settlementId);

    /** Merchant/currency groups with captured payments not yet claimed by a settlement. */
    @Query("""
            select distinct new com.vinayms.razorpayclone.payment.repository.SettleablePaymentGroup(
                p.merchantId, p.amount.currency)
            from Payment p
            where p.status = :status
              and p.capturedAt is not null
              and p.capturedAt < :cutoff
              and p.settlementId is null
            """)
    List<SettleablePaymentGroup> findSettleableGroups(
            @Param("status") PaymentStatus status,
            @Param("cutoff") LocalDateTime cutoff);

    /** Locks the unclaimed payments so two concurrent claims can't take the same payment. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select p from Payment p
            where p.merchantId = :merchantId
              and p.amount.currency = :currency
              and p.status = :status
              and p.capturedAt is not null
              and p.capturedAt < :cutoff
              and p.settlementId is null
            """)
    List<Payment> findSettleablePaymentsForUpdate(
            @Param("merchantId") UUID merchantId,
            @Param("currency") String currency,
            @Param("status") PaymentStatus status,
            @Param("cutoff") LocalDateTime cutoff);
}
