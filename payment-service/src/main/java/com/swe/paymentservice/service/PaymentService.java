package com.swe.paymentservice.service;

import com.swe.paymentservice.entity.Payment;

public interface PaymentService {
    Payment processPayment(ProcessPaymentCommand command);
}
