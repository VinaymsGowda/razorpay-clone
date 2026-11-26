package com.vinayms.razorpayclone.messaging.dlq;

public enum DlqStatus {
    /** Waiting for the DLQ poller to re-publish it. */
    PENDING,
    /** Re-published to the original / retry topic. */
    REPLAYED,
    /** Gave up after max replays; published to {@code <topic>.dlq} for inspection. */
    PARKED
}
