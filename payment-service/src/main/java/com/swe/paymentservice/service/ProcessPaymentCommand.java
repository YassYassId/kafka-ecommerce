package com.swe.paymentservice.service;

import com.swe.paymentservice.entity.Money;

import java.util.UUID;

public record ProcessPaymentCommand(
    UUID orderId,
    String businessKey,
    Money money
) {
}
