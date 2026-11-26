package com.vinayms.razorpayclone.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.vinayms.razorpayclone.common.advices.ApiError;
import com.vinayms.razorpayclone.common.advices.ApiResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Replaces the monolith's JwtAuthFilter / ApiKeyAuthFilter inside each service. The api-gateway
 * authenticates the caller and forwards trusted identity headers; this filter verifies the shared
 * internal token and turns those headers into a {@link MerchantContext} and a Spring Security
 * authentication.
 * <ul>
 *   <li>Gateway request (X-Auth-Type = JWT | API_KEY | PUBLIC): identity comes from X-Merchant-Id etc.</li>
 *   <li>Service-to-service call (no X-Auth-Type): granted the {@code INTERNAL} authority.</li>
 * </ul>
 */
@Slf4j
public class GatewayHeaderAuthFilter extends OncePerRequestFilter {

    public static final String INTERNAL_AUTHORITY = "INTERNAL";

    private final PlatformSecurityProperties properties;
    private final MerchantContext merchantContext;
    private final ObjectMapper objectMapper;

    public GatewayHeaderAuthFilter(PlatformSecurityProperties properties, MerchantContext merchantContext,
                                   ObjectMapper objectMapper) {
        this.properties = properties;
        this.merchantContext = merchantContext;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/actuator/health") || path.startsWith("/actuator/info");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!hasValidInternalToken(request)) {
            log.warn("Rejected {} {} without a valid internal token", request.getMethod(), request.getRequestURI());
            writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "Requests must come through the api-gateway");
            return;
        }

        String authType = request.getHeader(PlatformHeaders.AUTH_TYPE);
        String merchantIdHeader = request.getHeader(PlatformHeaders.MERCHANT_ID);
        String keyId = request.getHeader(PlatformHeaders.KEY_ID);
        String role = request.getHeader(PlatformHeaders.USER_ROLE);

        List<GrantedAuthority> authorities = new ArrayList<>();
        String principal = null;

        if (merchantIdHeader != null && !merchantIdHeader.isBlank()) {
            try {
                merchantContext.setMerchantId(UUID.fromString(merchantIdHeader));
            } catch (IllegalArgumentException ex) {
                writeError(response, HttpServletResponse.SC_BAD_REQUEST, "Invalid " + PlatformHeaders.MERCHANT_ID);
                return;
            }
            merchantContext.setKeyId(keyId);
            merchantContext.setRole(role);
            principal = keyId != null ? keyId : merchantIdHeader;
            if ("API_KEY".equals(authType)) {
                authorities.add(new SimpleGrantedAuthority("API_KEY_ROLE"));
            } else if (role != null && !role.isBlank()) {
                authorities.add(new SimpleGrantedAuthority(role));
            }
        }

        if (authType == null || authType.isBlank()) {
            // Service-to-service call (Feign / WebClient), not routed through the gateway.
            authorities.add(new SimpleGrantedAuthority(INTERNAL_AUTHORITY));
            if (principal == null) {
                principal = "internal-service";
            }
        }

        if (principal != null) {
            var auth = new UsernamePasswordAuthenticationToken(principal, null, authorities);
            SecurityContextHolder.getContext().setAuthentication(auth);
        }
        chain.doFilter(request, response);
    }

    private boolean hasValidInternalToken(HttpServletRequest request) {
        String expected = properties.getInternalToken();
        if (expected == null || expected.isBlank()) {
            throw new IllegalStateException("platform.security.internal-token is not configured");
        }
        String provided = request.getHeader(PlatformHeaders.INTERNAL_TOKEN);
        return provided != null && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), provided.getBytes(StandardCharsets.UTF_8));
    }

    private void writeError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(),
                new ApiResponse<>(ApiError.builder().message(message).build()));
    }
}
