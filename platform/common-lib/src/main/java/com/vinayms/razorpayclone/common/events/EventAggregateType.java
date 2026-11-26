package com.vinayms.razorpayclone.common.events;

/** Aggregate that produced an outbox event; each service maps the types it emits to a topic via {@code kafka.topics.<type>}. */
public enum EventAggregateType {
    MERCHANT,
    ORDER,
    PAYMENT,
    REFUND,
    SETTLEMENT
}
