package com.swe.paymentservice.service;

import com.swe.paymentservice.entity.Money;
import com.swe.paymentservice.entity.Payment;
import com.swe.paymentservice.entity.PaymentStatus;
import com.swe.paymentservice.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class PaymentServiceIntegrationTest {

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private PaymentRepository repository;

    @Test
    void shouldCreatePendingPayment() {
        UUID orderId = UUID.randomUUID();
        String businessKey = "TEST-" + UUID.randomUUID();

        Payment payment = paymentService.processPayment(
                new ProcessPaymentCommand(
                        orderId,
                        businessKey,
                        Money.of(new BigDecimal("400.00"), "MAD")
                )
        );

        assertNotNull(payment.getId());
        assertTrue(payment.getStatus() == PaymentStatus.SUCCEEDED || payment.getStatus() == PaymentStatus.FAILED);
        assertEquals(orderId, payment.getOrderId());
    }

    @Test
    void shouldReturnSamePaymentForRepeatedRequest() {
        UUID orderId = UUID.randomUUID();
        String businessKey = "TEST-" + UUID.randomUUID();

        ProcessPaymentCommand command = new ProcessPaymentCommand(
                orderId,
                businessKey,
                Money.of(new BigDecimal("400.00"), "MAD")
        );

        Payment first = paymentService.processPayment(command);
        Payment second = paymentService.processPayment(command);

        assertEquals(first.getId(), second.getId());
    }

    @Test
    void shouldRejectSameKeyWithDifferentAmount() {
        UUID orderId = UUID.randomUUID();
        String businessKey = "TEST-" + UUID.randomUUID();

        paymentService.processPayment(new ProcessPaymentCommand(
                orderId,
                businessKey,
                Money.of(new BigDecimal("400.00"), "MAD")
        ));

        assertThrows(IllegalArgumentException.class, () ->
                paymentService.processPayment(new ProcessPaymentCommand(
                        orderId,
                        businessKey,
                        Money.of(new BigDecimal("500.00"), "MAD")
                ))
        );
    }
}