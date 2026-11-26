package com.vinayms.razorpayclone.merchant.controller;

import com.vinayms.razorpayclone.common.exceptions.ResourceNotFoundException;
import com.vinayms.razorpayclone.merchant.dto.internal.ApiKeyVerifyRequest;
import com.vinayms.razorpayclone.merchant.dto.internal.ApiKeyVerifyResponse;
import com.vinayms.razorpayclone.merchant.dto.internal.SettlementAccountResponse;
import com.vinayms.razorpayclone.merchant.entity.Merchant;
import com.vinayms.razorpayclone.merchant.repository.MerchantRepository;
import com.vinayms.razorpayclone.merchant.service.ApiKeyVerificationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** Service-to-service endpoints. Not routed by the api-gateway; require the INTERNAL authority. */
@RestController
@RequestMapping("/internal")
@RequiredArgsConstructor
public class InternalMerchantController {

    private final ApiKeyVerificationService apiKeyVerificationService;
    private final MerchantRepository merchantRepository;

    /** Used by the api-gateway to authenticate {@code Basic base64(keyId:keySecret)} callers. */
    @PostMapping("/api-keys/verify")
    public ApiKeyVerifyResponse verifyApiKey(@RequestBody @Valid ApiKeyVerifyRequest request) {
        return apiKeyVerificationService.verify(request.keyId(), request.keySecret());
    }

    /** Used by settlement-service at payout time. */
    @GetMapping("/merchants/{merchantId}/settlement-account")
    @Transactional(readOnly = true)
    public SettlementAccountResponse settlementAccount(@PathVariable UUID merchantId) {
        Merchant merchant = merchantRepository.findById(merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("Merchant not found: " + merchantId));
        return new SettlementAccountResponse(
                merchant.getId(),
                merchant.getSettlementBankName(),
                merchant.getSettlementBankAccountNum(),
                merchant.getSettlementBankIfscCode(),
                merchant.getSettlementBankAccountHolderName());
    }
}
