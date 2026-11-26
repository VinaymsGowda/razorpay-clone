package com.vinayms.razorpayclone.gateway.support;

/** Must match common-lib's PlatformHeaders, which the services read. */
public final class GatewayHeaders {

    public static final String INTERNAL_TOKEN = "X-Internal-Token";
    public static final String MERCHANT_ID = "X-Merchant-Id";
    public static final String KEY_ID = "X-Key-Id";
    public static final String USER_ROLE = "X-User-Role";
    public static final String AUTH_TYPE = "X-Auth-Type";

    /** Headers a client must never be able to set itself. */
    public static final String[] TRUSTED = {INTERNAL_TOKEN, MERCHANT_ID, KEY_ID, USER_ROLE, AUTH_TYPE};

    private GatewayHeaders() {
    }
}
