package com.vinayms.razorpayclone.common.events;

import java.util.UUID;

public record MerchantEventPayload(
        UUID merchantId,
        String name,
        String email,
        String status
) {
}
