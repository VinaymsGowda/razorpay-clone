package com.vinayms.razorpayclone.messaging.dlq;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;

@RequiredArgsConstructor
@Slf4j
public class DlqPoller {

    private final DlqProcessor dlqProcessor;

    @Scheduled(fixedDelayString = "${messaging.dlq.poll-interval-ms:30000}")
    public void poll() {
        try {
            dlqProcessor.processBatch();
        } catch (Exception ex) {
            log.error("DLQ poll failed", ex);
        }
    }
}
