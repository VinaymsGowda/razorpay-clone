package com.vinayms.razorpayclone.vault.processor;

import com.vinayms.razorpayclone.vault.processor.dto.PaymentProcessorRequest;
import com.vinayms.razorpayclone.vault.processor.dto.PaymentProcessorResponse;

public interface PaymentProcessor {

    public PaymentProcessorResponse processPayment(PaymentProcessorRequest paymentRequest);
}
