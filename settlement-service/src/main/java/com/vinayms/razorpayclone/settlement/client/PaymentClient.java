package com.vinayms.razorpayclone.settlement.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** payment-service's internal settlement API, resolved through Eureka. */
@FeignClient(name = "payment-service", contextId = "paymentSettlementClient", path = "/internal/payments/settlements")
public interface PaymentClient {

    @GetMapping("/settleable-groups")
    List<SettleableGroup> settleableGroups(
            @RequestParam("cutoff") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime cutoff);

    @PostMapping("/claim")
    List<ClaimedPayment> claim(@RequestBody ClaimRequest request);

    @PostMapping("/{settlementId}/settle")
    SettleResult settle(@PathVariable("settlementId") UUID settlementId, @RequestBody SettleRequest request);

    @PostMapping("/{settlementId}/release")
    int release(@PathVariable("settlementId") UUID settlementId);

    record SettleableGroup(UUID merchantId, String currency) {
    }

    record ClaimRequest(UUID settlementId, UUID merchantId, String currency, LocalDateTime cutoff) {
    }

    record ClaimedPayment(UUID paymentId, int amountUnits, String currency) {
    }

    record SettleRequest(List<UUID> paymentIds) {
    }

    record SettleResult(boolean success, int settledCount, String failureCode, String failureReason) {
    }
}
