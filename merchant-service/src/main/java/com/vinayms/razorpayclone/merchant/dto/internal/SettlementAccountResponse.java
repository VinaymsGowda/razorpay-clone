package com.vinayms.razorpayclone.merchant.dto.internal;

import java.util.UUID;

/** Bank details settlement-service needs to pay a merchant out. */
public record SettlementAccountResponse(
        UUID merchantId,
        String bankName,
        String accountNumber,
        String ifscCode,
        String accountHolderName
) {
}
