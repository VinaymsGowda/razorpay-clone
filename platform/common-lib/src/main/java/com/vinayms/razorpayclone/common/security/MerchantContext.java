package com.vinayms.razorpayclone.common.security;

import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

/**
 * Request-scoped identity of the caller, populated by {@link GatewayHeaderAuthFilter} from the
 * trusted headers the api-gateway forwards. Registered as a request-scoped bean by
 * {@code CommonAutoConfiguration}.
 */
@Getter
@Setter
public class MerchantContext {

    private UUID merchantId;
    private String keyId;
    private String role;
}
