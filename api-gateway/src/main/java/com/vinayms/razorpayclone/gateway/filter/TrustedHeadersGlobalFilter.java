package com.vinayms.razorpayclone.gateway.filter;

import com.vinayms.razorpayclone.gateway.config.GatewaySecurityProperties;
import com.vinayms.razorpayclone.gateway.support.ErrorResponses;
import com.vinayms.razorpayclone.gateway.support.GatewayHeaders;
import lombok.RequiredArgsConstructor;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Runs before every route filter:
 * <ul>
 *   <li>blocks {@code /internal/**} (service-to-service only);</li>
 *   <li>strips any identity headers the client sent;</li>
 *   <li>adds the internal token and a default {@code X-Auth-Type: PUBLIC}, which the
 *       JwtAuth / ApiKeyAuth route filters override.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class TrustedHeadersGlobalFilter implements GlobalFilter, Ordered {

    private final GatewaySecurityProperties properties;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (path.startsWith("/internal/") || path.equals("/internal")) {
            return ErrorResponses.write(exchange, HttpStatus.NOT_FOUND, "Not found");
        }
        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(headers -> {
                    for (String name : GatewayHeaders.TRUSTED) {
                        headers.remove(name);
                    }
                    headers.set(GatewayHeaders.INTERNAL_TOKEN, properties.internalToken());
                    headers.set(GatewayHeaders.AUTH_TYPE, "PUBLIC");
                })
                .build();
        return chain.filter(exchange.mutate().request(request).build());
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
