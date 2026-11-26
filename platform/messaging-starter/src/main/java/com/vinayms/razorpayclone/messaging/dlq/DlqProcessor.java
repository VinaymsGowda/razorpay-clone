package com.vinayms.razorpayclone.messaging.dlq;

import com.vinayms.razorpayclone.common.events.EventHeaders;
import com.vinayms.razorpayclone.messaging.config.MessagingProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Re-publishes one batch of due DLQ rows to Kafka.
 * <ul>
 *   <li>OUTBOX rows go to their original topic (no consumer has seen them yet).</li>
 *   <li>CONSUMER rows go to this service's retry topic so only this service re-processes them.</li>
 *   <li>Once {@code max-replays} is reached, a row is published to {@code <original-topic>.dlq} and PARKED.</li>
 * </ul>
 */
@RequiredArgsConstructor
@Slf4j
public class DlqProcessor {

    private static final long SEND_TIMEOUT_SECONDS = 10;

    private final DlqRepository dlqRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final MessagingProperties properties;

    @Transactional
    public void processBatch() {
        List<DlqEvent> due = dlqRepository.findDue(DlqStatus.PENDING, LocalDateTime.now(),
                PageRequest.ofSize(properties.getBatchSize()));
        for (DlqEvent event : due) {
            if (event.getReplayCount() >= properties.getMaxReplays()) {
                park(event);
            } else {
                replay(event);
            }
        }
    }

    private void replay(DlqEvent event) {
        String target = event.getSource() == DlqSource.OUTBOX ? event.getOriginalTopic() : properties.getRetryTopic();
        int nextCount = event.getReplayCount() + 1;
        try {
            send(event, target, nextCount);
            event.setReplayCount(nextCount);
            event.setStatus(DlqStatus.REPLAYED);
            event.setReplayedAt(LocalDateTime.now());
            log.info("DLQ {} replayed to {} (replay #{})", event.getId(), target, nextCount);
        } catch (Exception ex) {
            event.setReplayCount(nextCount);
            event.setError(DlqService.truncate("Replay failed: " + ex.getMessage()));
            event.setNextAttemptAt(LocalDateTime.now().plus(backoffFor(nextCount)));
            log.warn("DLQ {} replay #{} to {} failed: {}", event.getId(), nextCount, target, ex.getMessage());
        }
    }

    private void park(DlqEvent event) {
        String target = properties.parkedTopicFor(event.getOriginalTopic());
        try {
            send(event, target, event.getReplayCount());
            event.setStatus(DlqStatus.PARKED);
            event.setParkedAt(LocalDateTime.now());
            log.error("DLQ {} PARKED to {} after {} replays", event.getId(), target, event.getReplayCount());
        } catch (Exception ex) {
            event.setNextAttemptAt(LocalDateTime.now().plus(backoffFor(event.getReplayCount())));
            log.warn("DLQ {} could not be parked to {}: {}", event.getId(), target, ex.getMessage());
        }
    }

    private void send(DlqEvent event, String topic, int replayCount) throws Exception {
        ProducerRecord<String, String> record = new ProducerRecord<>(topic, null, event.getMessageKey(), event.getPayload());
        if (event.getHeaders() != null) {
            for (Map.Entry<String, String> h : event.getHeaders().entrySet()) {
                if (h.getValue() == null
                        || h.getKey().equals(EventHeaders.DLQ_REPLAY_COUNT)
                        || h.getKey().equals(EventHeaders.ORIGINAL_TOPIC)
                        || h.getKey().equals(EventHeaders.DLQ_ERROR)) {
                    continue;
                }
                record.headers().add(h.getKey(), h.getValue().getBytes(StandardCharsets.UTF_8));
            }
        }
        record.headers()
                .add(EventHeaders.DLQ_REPLAY_COUNT, String.valueOf(replayCount).getBytes(StandardCharsets.UTF_8))
                .add(EventHeaders.ORIGINAL_TOPIC, event.getOriginalTopic().getBytes(StandardCharsets.UTF_8));
        if (event.getError() != null) {
            record.headers().add(EventHeaders.DLQ_ERROR, event.getError().getBytes(StandardCharsets.UTF_8));
        }
        kafkaTemplate.send(record).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    private Duration backoffFor(int attempts) {
        List<Integer> schedule = properties.getBackoffSeconds();
        if (schedule == null || schedule.isEmpty()) {
            return Duration.ofMinutes(5);
        }
        int index = Math.min(Math.max(attempts - 1, 0), schedule.size() - 1);
        return Duration.ofSeconds(schedule.get(index));
    }
}
