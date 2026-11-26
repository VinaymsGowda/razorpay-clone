package com.vinayms.razorpayclone.messaging.dlq;

import com.vinayms.razorpayclone.common.events.EventHeaders;
import com.vinayms.razorpayclone.common.exceptions.ResourceNotFoundException;
import com.vinayms.razorpayclone.messaging.outbox.OutboxEntity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Write API for the DLQ table. */
@RequiredArgsConstructor
@Slf4j
public class DlqService {

    private static final int MAX_ERROR_LENGTH = 2000;

    private final DlqRepository dlqRepository;

    /** Called by the outbox processor, inside its transaction, when an event exhausts its publish attempts. */
    @Transactional(propagation = Propagation.MANDATORY)
    public DlqEvent recordOutboxFailure(OutboxEntity event, String error) {
        DlqEvent dlq = new DlqEvent();
        dlq.setSource(DlqSource.OUTBOX);
        dlq.setEventId(event.getId().toString());
        dlq.setEventType(event.getEventType());
        dlq.setAggregateType(event.getAggregateType().name());
        dlq.setAggregateId(event.getAggregateId().toString());
        dlq.setOriginalTopic(event.getTopic());
        dlq.setMessageKey(event.getAggregateId().toString());
        Map<String, String> headers = new HashMap<>();
        headers.put(EventHeaders.EVENT_ID, event.getId().toString());
        headers.put(EventHeaders.EVENT_TYPE, event.getEventType());
        headers.put(EventHeaders.AGGREGATE_TYPE, event.getAggregateType().name());
        dlq.setHeaders(headers);
        dlq.setPayload(event.getPayload());
        dlq.setError(truncate(error));
        dlq.setReplayCount(0);
        dlq.setStatus(DlqStatus.PENDING);
        dlq.setNextAttemptAt(LocalDateTime.now());
        DlqEvent saved = dlqRepository.save(dlq);
        log.error("Outbox event {} moved to DLQ {} ({})", event.getId(), saved.getId(), error);
        return saved;
    }

    /**
     * Called by the Kafka error handler once in-memory retries are exhausted. Runs in its own
     * transaction; if it fails, the exception propagates and the record is re-delivered, so nothing
     * is lost.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public DlqEvent recordConsumerFailure(ConsumerRecord<?, ?> record, Exception error) {
        Map<String, String> headers = new HashMap<>();
        for (Header header : record.headers()) {
            headers.put(header.key(), header.value() == null ? null : new String(header.value(), StandardCharsets.UTF_8));
        }
        String originalTopic = headers.getOrDefault(EventHeaders.ORIGINAL_TOPIC, record.topic());
        int replayCount = parseInt(headers.get(EventHeaders.DLQ_REPLAY_COUNT));

        DlqEvent dlq = new DlqEvent();
        dlq.setSource(DlqSource.CONSUMER);
        dlq.setEventId(headers.get(EventHeaders.EVENT_ID));
        dlq.setEventType(headers.get(EventHeaders.EVENT_TYPE));
        dlq.setAggregateType(headers.get(EventHeaders.AGGREGATE_TYPE));
        dlq.setAggregateId(asString(record.key()));
        dlq.setOriginalTopic(originalTopic);
        dlq.setKafkaPartition(record.partition());
        dlq.setKafkaOffset(record.offset());
        dlq.setMessageKey(asString(record.key()));
        dlq.setHeaders(headers);
        dlq.setPayload(asString(record.value()));
        dlq.setError(truncate(rootMessage(error)));
        dlq.setReplayCount(replayCount);
        dlq.setStatus(DlqStatus.PENDING);
        dlq.setNextAttemptAt(LocalDateTime.now());
        DlqEvent saved = dlqRepository.save(dlq);
        log.error("Kafka record {}-{}@{} moved to DLQ {} after consumer retries (replay #{}): {}",
                record.topic(), record.partition(), record.offset(), saved.getId(), replayCount, saved.getError());
        return saved;
    }

    /** Manual replay: resets the row so the poller re-publishes it on its next run. */
    @Transactional
    public DlqEvent requeue(UUID id) {
        DlqEvent dlq = dlqRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("DLQ event not found: " + id));
        dlq.setStatus(DlqStatus.PENDING);
        dlq.setReplayCount(0);
        dlq.setNextAttemptAt(LocalDateTime.now());
        return dlq;
    }

    @Transactional(readOnly = true)
    public List<DlqEvent> list(DlqStatus status, int limit) {
        return dlqRepository.findByStatusOrderByCreatedAtDesc(status, PageRequest.ofSize(Math.max(1, Math.min(limit, 500))));
    }

    private static String asString(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof byte[] bytes) {
            return new String(bytes, StandardCharsets.UTF_8);
        }
        return value.toString();
    }

    private static int parseInt(String value) {
        if (value == null) {
            return 0;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private static String rootMessage(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root.getClass().getSimpleName() + ": " + root.getMessage();
    }

    static String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() <= MAX_ERROR_LENGTH ? message : message.substring(0, MAX_ERROR_LENGTH);
    }
}
