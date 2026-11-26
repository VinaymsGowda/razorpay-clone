package com.vinayms.razorpayclone.common.feign;

import com.vinayms.razorpayclone.common.security.PlatformHeaders;
import com.vinayms.razorpayclone.common.security.PlatformSecurityProperties;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Adds the internal token to every Feign call and forwards the caller's merchant id when the call
 * is made while handling an inbound HTTP request (it is absent for scheduler-driven calls).
 */
public class HeaderPropagationInterceptor implements RequestInterceptor {

    private final PlatformSecurityProperties properties;

    public HeaderPropagationInterceptor(PlatformSecurityProperties properties) {
        this.properties = properties;
    }

    @Override
    public void apply(RequestTemplate template) {
        template.header(PlatformHeaders.INTERNAL_TOKEN, properties.getInternalToken());
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest request = attrs.getRequest();
            String merchantId = request.getHeader(PlatformHeaders.MERCHANT_ID);
            if (merchantId != null) {
                template.header(PlatformHeaders.MERCHANT_ID, merchantId);
            }
        }
    }
}
