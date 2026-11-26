package com.vinayms.razorpayclone.settlement.repository;

import com.vinayms.razorpayclone.settlement.entity.SettlementPayment;
import com.vinayms.razorpayclone.settlement.entity.SettlementPaymentId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SettlementPaymentRepository extends JpaRepository<SettlementPayment, SettlementPaymentId> {

    List<SettlementPayment> findByIdSettlementId(UUID settlementId);
}
