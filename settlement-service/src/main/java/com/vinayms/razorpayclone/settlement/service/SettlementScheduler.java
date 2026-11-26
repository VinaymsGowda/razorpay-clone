package com.vinayms.razorpayclone.settlement.service;

import com.vinayms.razorpayclone.settlement.client.PaymentClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class SettlementScheduler {

    private final SettlementProperties settlementProperties;
    private final PaymentClient paymentClient;
    private final SettlementService settlementService;

    @Scheduled(cron = "${settlement.create-cron:0 0 1 * * *}", zone = "${settlement.zone:Asia/Kolkata}")
    public void createDailySettlements() {
        ZoneId zone = ZoneId.of(settlementProperties.getZone());
        LocalDateTime cutoff = LocalDate.now(zone)
                .minusDays(settlementProperties.getHoldDays())
                .atStartOfDay();

        List<PaymentClient.SettleableGroup> groups;
        try {
            groups = paymentClient.settleableGroups(cutoff);
        } catch (RuntimeException ex) {
            log.error("Could not fetch settleable payment groups from payment-service; skipping this run", ex);
            return;
        }
        log.info("Settlement creation cutoff {} found {} merchant groups", cutoff, groups.size());

        for (PaymentClient.SettleableGroup group : groups) {
            try {
                settlementService.createForMerchant(group.merchantId(), group.currency(), cutoff);
            } catch (RuntimeException ex) {
                log.error("Failed to create settlement for merchant {} currency {}",
                        group.merchantId(), group.currency(), ex);
            }
        }
    }
}
