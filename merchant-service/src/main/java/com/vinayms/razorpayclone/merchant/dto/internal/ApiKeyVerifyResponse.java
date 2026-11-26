package com.vinayms.razorpayclone.merchant.dto.internal;

import com.vinayms.razorpayclone.merchant.enums.Environment;

import java.util.UUID;

public record ApiKeyVerifyResponse(UUID merchantId, String keyId, Environment environment) {
}
