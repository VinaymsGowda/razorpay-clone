package com.vinayms.razorpayclone.common.security;

/** HTTP headers the api-gateway sets after authenticating a caller; trusted only with a valid internal token. */
public final class PlatformHeaders {

    public static final String INTERNAL_TOKEN = "X-Internal-Token";
    public static final String MERCHANT_ID = "X-Merchant-Id";
    public static final String KEY_ID = "X-Key-Id";
    public static final String USER_ROLE = "X-User-Role";
    public static final String AUTH_TYPE = "X-Auth-Type";

    private PlatformHeaders() {
    }
}
