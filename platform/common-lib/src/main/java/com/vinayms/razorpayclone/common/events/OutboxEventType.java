package com.vinayms.razorpayclone.common.events;

public enum OutboxEventType {
    MERCHANT_CREATED,
    ORDER_CREATED,
    ORDER_CANCELED,
    PAYMENT_INITIATED,
    PAYMENT_CAPTURED,
    PAYMENT_FAILED,
    SETTLEMENT_PROCESSED,
    SETTLEMENT_FAILED
}
