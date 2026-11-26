package com.vinayms.razorpayclone.messaging.dlq;

import com.vinayms.razorpayclone.common.entity.BaseAuditableEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Per-service dead-letter table. Holds outbox events that could not be published and Kafka
 * records this service could not consume. {@code DlqProcessor} polls it and re-publishes rows.
 */
@Entity
@Table(name = "dlq_event",
        indexes = {
                @Index(name = "idx_dlq_status_next_attempt", columnList = "status, next_attempt_at, created_at"),
                @Index(name = "idx_dlq_event_id", columnList = "event_id")
        })
@Getter
@Setter
@NoArgsConstructor
public class DlqEvent extends BaseAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DlqSource source;

    @Column(name = "event_id", length = 100)
    private String eventId;

    @Column(name = "event_type", length = 100)
    private String eventType;

    @Column(name = "aggregate_type", length = 30)
    private String aggregateType;

    @Column(name = "aggregate_id", length = 100)
    private String aggregateId;

    @Column(name = "original_topic", nullable = false)
    private String originalTopic;

    @Column(name = "kafka_partition")
    private Integer kafkaPartition;

    @Column(name = "kafka_offset")
    private Long kafkaOffset;

    @Column(name = "message_key")
    private String messageKey;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "headers", columnDefinition = "jsonb")
    private Map<String, String> headers = new HashMap<>();

    /** Raw record value. TEXT rather than jsonb because a poison message may not be valid JSON. */
    @Column(name = "payload", columnDefinition = "TEXT")
    private String payload;

    @Column(name = "error", columnDefinition = "TEXT")
    private String error;

    @Column(name = "replay_count", nullable = false)
    private Integer replayCount = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DlqStatus status = DlqStatus.PENDING;

    @Column(name = "next_attempt_at", nullable = false)
    private LocalDateTime nextAttemptAt;

    @Column(name = "replayed_at")
    private LocalDateTime replayedAt;

    @Column(name = "parked_at")
    private LocalDateTime parkedAt;
}
