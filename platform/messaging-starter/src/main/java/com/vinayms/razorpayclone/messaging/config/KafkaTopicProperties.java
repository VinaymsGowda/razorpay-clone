package com.vinayms.razorpayclone.messaging.config;

import com.vinayms.razorpayclone.common.events.EventAggregateType;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Binds the top-level {@code kafka} block of a service's application.yaml.
 * Named differently from Spring Boot's own KafkaProperties to avoid confusion.
 * <p>
 * Each service lists only the topics it produces to or consumes from, e.g.
 * {@code kafka.topics.payment: payments.events}. Unlike the monolith, missing aggregate types are
 * not an error at startup; only recording an event for an unconfigured type fails.
 */
@ConfigurationProperties(prefix = "kafka")
@Getter
@Setter
public class KafkaTopicProperties {

    private Map<String, String> topics = new HashMap<>();
    private int partitions = 3;
    private int replicas = 1;

    public String getTopic(EventAggregateType aggregateType) {
        String topic = topics.get(aggregateType.name().toLowerCase(Locale.ROOT));
        if (topic == null || topic.isBlank()) {
            throw new IllegalStateException("No Kafka topic configured for aggregate type: " + aggregateType
                    + " (expected kafka.topics." + aggregateType.name().toLowerCase(Locale.ROOT) + ")");
        }
        return topic;
    }

    /** Distinct, non-blank topic names this service declared. */
    public Set<String> configuredTopics() {
        Set<String> names = new LinkedHashSet<>();
        topics.values().stream().filter(t -> t != null && !t.isBlank()).forEach(names::add);
        return names;
    }
}
