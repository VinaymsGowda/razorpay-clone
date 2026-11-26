package com.vinayms.razorpayclone.payment.client;

import com.vinayms.razorpayclone.common.entity.Money;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.Map;
import java.util.UUID;

/** vault-service, resolved through Eureka. The internal token is added by common-lib's HeaderPropagationInterceptor. */
@FeignClient(name = "vault-service", path = "/internal/vault")
public interface VaultClient {

    @PostMapping("/charge")
    ChargeResponse charge(@RequestBody ChargeRequest request);

    record ChargeRequest(UUID paymentId, String token, Money amount, Map<String, Object> methodDetails) {
    }

    record ChargeResponse(Status status, String processorRef, String bankReference, String errorCode,
                          String errorDescription) {
        public enum Status { PENDING, SUCCESS, FAILED }
    }
}
