package com.swe.paymentservice.provider;

import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.UUID;

@Component
public class SimulatedPaymentProvider implements PaymentProvider {

    @Override
    public PaymentProviderResult process(PaymentProviderRequest request) {

        Objects.requireNonNull(request, "Payment request must not be null");
        Objects.requireNonNull(request.paymentId(), "Payment ID must not be null");
        Objects.requireNonNull(request.orderId(), "Order ID must not be null");
        Objects.requireNonNull(request.money(), "Money must not be null");

        UUID orderId = request.orderId();

        // Stable outcome for the same order.
        boolean successful = (orderId.hashCode() & 1) == 0;

        if (successful) {
            String providerReference =
                    "SIM-" + request.paymentId();

            return PaymentProviderResult.success(providerReference);
        }

        return PaymentProviderResult.failure("SIMULATED_DECLINE");
    }
}