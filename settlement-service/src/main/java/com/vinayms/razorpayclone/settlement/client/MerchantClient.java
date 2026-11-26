package com.vinayms.razorpayclone.settlement.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.UUID;

/** merchant-service's internal API, resolved through Eureka. */
@FeignClient(name = "merchant-service", path = "/internal/merchants")
public interface MerchantClient {

    @GetMapping("/{merchantId}/settlement-account")
    SettlementAccount settlementAccount(@PathVariable("merchantId") UUID merchantId);

    record SettlementAccount(UUID merchantId, String bankName, String accountNumber, String ifscCode,
                             String accountHolderName) {
    }
}
