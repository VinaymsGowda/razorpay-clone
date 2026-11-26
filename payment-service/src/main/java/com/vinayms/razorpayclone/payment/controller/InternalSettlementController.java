package com.vinayms.razorpayclone.payment.controller;

import com.vinayms.razorpayclone.payment.dto.internal.SettlementDtos.ClaimRequest;
import com.vinayms.razorpayclone.payment.dto.internal.SettlementDtos.ClaimedPayment;
import com.vinayms.razorpayclone.payment.dto.internal.SettlementDtos.SettleRequest;
import com.vinayms.razorpayclone.payment.dto.internal.SettlementDtos.SettleResult;
import com.vinayms.razorpayclone.payment.repository.SettleablePaymentGroup;
import com.vinayms.razorpayclone.payment.service.PaymentSettlementService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Called by settlement-service. Not routed by the api-gateway. */
@RestController
@RequestMapping("/internal/payments/settlements")
@RequiredArgsConstructor
public class InternalSettlementController {

    private final PaymentSettlementService paymentSettlementService;

    @GetMapping("/settleable-groups")
    public List<SettleablePaymentGroup> settleableGroups(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime cutoff) {
        return paymentSettlementService.settleableGroups(cutoff);
    }

    @PostMapping("/claim")
    public List<ClaimedPayment> claim(@RequestBody @Valid ClaimRequest request) {
        return paymentSettlementService.claim(request);
    }

    @PostMapping("/{settlementId}/settle")
    public SettleResult settle(@PathVariable UUID settlementId, @RequestBody @Valid SettleRequest request) {
        return paymentSettlementService.settle(settlementId, request.paymentIds());
    }

    @PostMapping("/{settlementId}/release")
    public int release(@PathVariable UUID settlementId) {
        return paymentSettlementService.release(settlementId);
    }
}
