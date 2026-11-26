package com.vinayms.razorpayclone.common.security;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@ConfigurationProperties(prefix = "platform.security")
public class PlatformSecurityProperties {

    /**
     * Shared secret the api-gateway and internal Feign clients send in {@code X-Internal-Token}.
     * Requests without it are rejected, so a service reached directly (bypassing the gateway) never
     * trusts caller-supplied identity headers.
     */
    private String internalToken;

    /** Ant patterns that need no authenticated merchant (e.g. signup/login). */
    private List<String> publicPaths = new ArrayList<>();
}
