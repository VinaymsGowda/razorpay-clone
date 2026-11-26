package com.vinayms.razorpayclone.vault.controller;

import com.vinayms.razorpayclone.common.enums.PaymentMethod;
import com.vinayms.razorpayclone.vault.dto.internal.VaultChargeRequest;
import com.vinayms.razorpayclone.vault.dto.internal.VaultChargeResponse;
import com.vinayms.razorpayclone.vault.service.VaultService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Called by payment-service's CardPaymentStrategy. Not routed by the api-gateway. */
@RestController
@RequestMapping("/internal/vault")
@RequiredArgsConstructor
public class InternalVaultController {

    private final VaultService vaultService;

    @PostMapping("/charge")
    public VaultChargeResponse charge(@RequestBody @Valid VaultChargeRequest request) {
        return VaultChargeResponse.from(vaultService.charge(
                request.paymentId(), request.token(), request.amount(), request.methodDetails(), PaymentMethod.CARD));
    }
}
