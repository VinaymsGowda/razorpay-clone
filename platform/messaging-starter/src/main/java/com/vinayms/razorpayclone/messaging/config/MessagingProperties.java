package com.vinayms.razorpayclone.messaging.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/** {@code messaging.dlq.*} settings for the per-service DLQ table and its poller. */
@ConfigurationProperties(prefix = "messaging.dlq")
@Getter
@Setter
public class MessagingProperties {

    /** How often the DLQ poller runs. */
    private long pollIntervalMs = 30_000;

    private int batchSize = 50;

    /** Re-publish attempts before a row is PARKED to {@code <topic><parkedSuffix>}. */
    private int maxReplays = 3;

    /** Delay before the 1st, 2nd, ... replay. The last value repeats. */
    private List<Integer> backoffSeconds = new ArrayList<>(List.of(30, 120, 600));

    /**
     * Topic consumer failures are replayed to. It is service-specific so a replay is seen only by
     * this service's listeners, not by every consumer group of the original topic. Defaults to
     * {@code <spring.application.name>.retry}.
     */
    private String retryTopic;

    private String parkedSuffix = ".dlq";

    /** In-memory retries (with exponential backoff) before a consumer failure goes to the DLQ table. */
    private int consumerRetries = 3;

    private long consumerInitialBackoffMs = 1_000;

    public String parkedTopicFor(String originalTopic) {
        return originalTopic + parkedSuffix;
    }
}
