package com.vinayms.razorpayclone.common.audit;

import com.vinayms.razorpayclone.common.security.MerchantContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.AuditorAware;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.Optional;

/**
 * Fills createdBy/updatedBy from the request's {@link MerchantContext}. Schedulers, pollers and
 * Kafka listeners run outside a request, so they are audited as SYSTEM without touching the
 * request-scoped bean.
 */
@Slf4j
@RequiredArgsConstructor
public class AuditAwareImpl implements AuditorAware<String> {

    private static final Optional<String> SYSTEM = Optional.of("SYSTEM");

    private final MerchantContext merchantContext;

    @Override
    public Optional<String> getCurrentAuditor() {
        if (RequestContextHolder.getRequestAttributes() == null) {
            return SYSTEM;
        }
        try {
            if (merchantContext.getKeyId() != null) {
                return Optional.of(merchantContext.getKeyId());
            }
            if (merchantContext.getMerchantId() != null) {
                return Optional.of(merchantContext.getMerchantId().toString());
            }
            return Optional.empty();
        } catch (Exception ex) {
            log.warn("Could not resolve auditor: {}", ex.getMessage());
            return SYSTEM;
        }
    }
}
