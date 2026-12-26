package com.swe.paymentservice.service;

import com.swe.paymentservice.entity.Payment;
import com.swe.paymentservice.entity.PaymentStatus;
import com.swe.paymentservice.provider.PaymentProvider;
import com.swe.paymentservice.provider.PaymentProviderRequest;
import com.swe.paymentservice.provider.PaymentProviderResult;
import com.swe.paymentservice.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {
    private final PaymentRepository repository;
    private final PaymentProvider provider;
    private final TransactionTemplate transactions;


    @Override
    public Payment processPayment(ProcessPaymentCommand command) {
        validateCommand(command);

        Payment payment = findOrCreatePayment(command);

        if (payment.getStatus() != PaymentStatus.PENDING) {
            return payment;
        }

        UUID executionToken = UUID.randomUUID();

        if (!tryClaimPayment(payment.getId(), executionToken)) {
            return repository.findById(payment.getId()).orElseThrow();
        }

        PaymentProviderResult result = provider.process(
                new PaymentProviderRequest(payment.getId(), payment.getOrderId(),
                        payment.getMoney())
        );

        finalizePayment(payment.getId(), executionToken, result);

        return repository.findById(payment.getId()).orElseThrow();
    }

    private Payment findOrCreatePayment(ProcessPaymentCommand command) {
        return transactions.execute(status -> {
            return repository.findByBusinessKey(command.businessKey())
                    .map(existing -> {
                        if (!existing.getOrderId().equals(command.orderId())
                                || !existing.getMoney().equals(command.money())) {
                            throw new IllegalArgumentException("Business key already belongs to a different payment");
                        }

                        return existing;
                    })
                    .orElseGet(() -> repository.saveAndFlush(
                            new Payment(command.orderId(), command.businessKey(),
                                    command.money())
                    ));
        });
    }

    private boolean tryClaimPayment(UUID paymentId, UUID executionToken) {
        Instant now = Instant.now();

        Integer updatedRows = transactions.execute(status ->
                repository.tryAcquireExecution(
                        paymentId,
                        executionToken,
                        now,
                        now.plusSeconds(60),
                        PaymentStatus.PENDING
                )
        );

        return updatedRows != null && updatedRows == 1;
    }

    private void validateCommand(ProcessPaymentCommand command) {
        if (command == null) {
            throw new IllegalArgumentException("Payment command must not be null");
        }

        if (command.orderId() == null) {
            throw new IllegalArgumentException("Order ID must not be null");
        }

        if (command.businessKey() == null
                || command.businessKey().isBlank()) {
            throw new IllegalArgumentException("Business key must not be blank");
        }

        if (command.money() == null) {
            throw new IllegalArgumentException("Money must not be null");
        }
    }

    private void finalizePayment(UUID paymentId, UUID executionToken, PaymentProviderResult result) {
        Instant now = Instant.now();

        Integer updatedRows = transactions.execute(status -> {
            if (result.successful()) {
                return repository.markSucceededIfOwned(
                        paymentId,
                        executionToken,
                        result.providerReference(),
                        now,
                        PaymentStatus.PENDING,
                        PaymentStatus.SUCCEEDED
                );
            }

            return repository.markFailedIfOwned(
                    paymentId,
                    executionToken,
                    result.failureCode(),
                    now,
                    PaymentStatus.PENDING,
                    PaymentStatus.FAILED
            );
        });

        if (updatedRows == null || updatedRows != 1) {
            throw new IllegalStateException(
                    "Payment finalization rejected: execution lease lost or payment already finalized"
            );
        }
    }
}
