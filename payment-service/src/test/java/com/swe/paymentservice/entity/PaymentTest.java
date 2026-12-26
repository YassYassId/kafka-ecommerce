package com.swe.paymentservice.entity;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PaymentTest {

    @Test
    void newPaymentShouldBePending() {
        Payment payment = new Payment(
                UUID.randomUUID(),
                "PAY-123",
                Money.of(new BigDecimal("400.00"), "MAD")
        );

        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        assertNotNull(payment.getId());
    }

    @Test
    void successfulPaymentShouldNotTransitionAgain() {
        Payment payment = new Payment(
                UUID.randomUUID(),
                "PAY-123",
                Money.of(new BigDecimal("400.00"), "MAD")
        );

        payment.markSucceeded("SIM-123");

        assertEquals(PaymentStatus.SUCCEEDED, payment.getStatus());

        assertThrows(
                IllegalStateException.class,
                () -> payment.markFailed("DECLINED")
        );
    }

    @Test
    void shouldAcquireExecutionLease() {
        Payment payment = new Payment(
                UUID.randomUUID(),
                "PAY-123",
                Money.of(new BigDecimal("400.00"), "MAD")
        );

        Instant now = Instant.parse("2026-12-18T12:00:00Z");
        UUID token = UUID.randomUUID();

        boolean acquired = payment.acquireExecution(
                token,
                now,
                now.plusSeconds(60)
        );

        assertTrue(acquired);
        assertTrue(payment.ownsExecution(token, now.plusSeconds(1)));
    }

    @Test
    void shouldRejectSecondClaimWhileLeaseActive() {
        Payment payment = new Payment(
                UUID.randomUUID(),
                "PAY-123",
                Money.of(new BigDecimal("400.00"), "MAD")
        );

        Instant now = Instant.parse("2026-12-18T12:00:00Z");

        assertTrue(payment.acquireExecution(
                UUID.randomUUID(),
                now,
                now.plusSeconds(60)
        ));

        assertFalse(payment.acquireExecution(
                UUID.randomUUID(),
                now.plusSeconds(10),
                now.plusSeconds(70)
        ));
    }

    @Test
    void shouldAllowReclaimAfterLeaseExpiry() {
        Payment payment = new Payment(
                UUID.randomUUID(),
                "PAY-123",
                Money.of(new BigDecimal("400.00"), "MAD")
        );

        Instant now = Instant.parse("2026-12-18T12:00:00Z");

        assertTrue(payment.acquireExecution(
                UUID.randomUUID(),
                now,
                now.plusSeconds(60)
        ));

        UUID newToken = UUID.randomUUID();

        assertTrue(payment.acquireExecution(
                newToken,
                now.plusSeconds(61),
                now.plusSeconds(121)
        ));

        assertTrue(payment.ownsExecution(
                newToken,
                now.plusSeconds(62)
        ));
    }
}
