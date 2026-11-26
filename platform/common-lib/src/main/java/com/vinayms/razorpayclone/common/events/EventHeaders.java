package com.vinayms.razorpayclone.common.events;

/** Kafka record headers shared by producers (outbox/DLQ pollers) and consumers. */
public final class EventHeaders {

    public static final String EVENT_ID = "event-id";
    public static final String EVENT_TYPE = "event-type";
    public static final String AGGREGATE_TYPE = "aggregate-type";
    /** How many times this record has been re-published from a DLQ table. */
    public static final String DLQ_REPLAY_COUNT = "dlq-replay-count";
    /** Topic the record was first published to (set on retry / parked records). */
    public static final String ORIGINAL_TOPIC = "original-topic";
    public static final String DLQ_ERROR = "dlq-error";

    private EventHeaders() {
    }
}
