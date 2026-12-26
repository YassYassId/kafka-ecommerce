package com.swe.paymentservice.entity;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class MoneyTest {

    @Test
    void shouldConsiderEquivalentMoneyValuesEqual() {
        Money first = Money.of(new BigDecimal("400"), "mad");
        Money second = Money.of(new BigDecimal("400.00"), "MAD");

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
    }

    @Test
    void shouldRejectDifferentAmountsAsEqual() {
        Money first = Money.of(new BigDecimal("400.00"), "MAD");
        Money second = Money.of(new BigDecimal("500.00"), "MAD");

        assertNotEquals(first, second);
    }
}