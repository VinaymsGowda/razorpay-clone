package com.vinayms.razorpayclone.merchant.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * The HTTP filter chain comes from common-lib (gateway-header authentication; signup/login are
 * listed under {@code platform.security.public-paths}). JWT validation and API-key checks moved to
 * the api-gateway. This service still authenticates passwords on login.
 */
@Configuration
public class WebSecurityConfig {

    @Bean
    public AuthenticationManager authenticationManager(
            MerchantUserDetails merchantUserDetails,
            PasswordEncoder passwordEncoder
    ) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(merchantUserDetails);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }
}
