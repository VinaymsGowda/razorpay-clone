package com.vinayms.razorpayclone.messaging.dlq;

/** Where a dead-lettered record came from. */
public enum DlqSource {
    /** Outbox row that exhausted its Kafka publish attempts. */
    OUTBOX,
    /** Kafka record a local consumer could not process after in-memory retries. */
    CONSUMER
}
