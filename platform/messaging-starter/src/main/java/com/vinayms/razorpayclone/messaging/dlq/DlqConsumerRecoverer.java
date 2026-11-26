package com.vinayms.razorpayclone.messaging.dlq;

import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;

/**
 * Final step of the Kafka {@code DefaultErrorHandler}: persists the failed record into the local
 * {@code dlq_event} table. Throwing from here makes the error handler re-deliver the record.
 */
@RequiredArgsConstructor
public class DlqConsumerRecoverer implements ConsumerRecordRecoverer {

    private final DlqService dlqService;

    @Override
    public void accept(ConsumerRecord<?, ?> record, Exception exception) {
        dlqService.recordConsumerFailure(record, exception);
    }
}
