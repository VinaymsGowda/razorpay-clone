package com.vinayms.razorpayclone.payment.gateway.strategy;

import com.vinayms.razorpayclone.payment.client.VaultClient;
import com.vinayms.razorpayclone.payment.gateway.PaymentStrategy;
import com.vinayms.razorpayclone.payment.gateway.dto.PaymentRequest;
import com.vinayms.razorpayclone.payment.gateway.dto.PaymentResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Card payments are charged by vault-service, which holds the encrypted PAN and the card processor.
 * Any remote failure (vault down, timeout, open circuit breaker) becomes a FAILED payment instead
 * of a 500, matching the monolith's catch-all in VaultServiceImpl.charge.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CardPaymentStrategy implements PaymentStrategy {

    static final String VAULT_UNAVAILABLE = "VAULT_UNAVAILABLE";

    private final VaultClient vaultClient;

    @Override
    public PaymentResult initiate(PaymentRequest paymentRequest) {
        String token = (String) paymentRequest.methodDetails().get("token");
        VaultClient.ChargeResponse response;
        try {
            response = vaultClient.charge(new VaultClient.ChargeRequest(
                    paymentRequest.paymentId(), token, paymentRequest.amount(), paymentRequest.methodDetails()));
        } catch (RuntimeException ex) {
            log.error("Vault charge call failed for payment {}", paymentRequest.paymentId(), ex);
            return new PaymentResult.Failed(VAULT_UNAVAILABLE, "Card vault is unavailable: " + ex.getMessage());
        }

        return switch (response.status()) {
            case PENDING -> new PaymentResult.Pending(response.processorRef());
            case SUCCESS -> new PaymentResult.Success(response.bankReference());
            case FAILED -> new PaymentResult.Failed(response.errorCode(), response.errorDescription());
        };
    }

    @Override
    public PaymentResult capture(UUID paymentId) {
        return new PaymentResult.Success("CARD_SUCCESS_REF");
    }
}
