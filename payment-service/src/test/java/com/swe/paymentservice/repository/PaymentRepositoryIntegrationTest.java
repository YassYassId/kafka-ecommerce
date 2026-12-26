package com.swe.paymentservice.repository;

import com.swe.paymentservice.entity.Money;
import com.swe.paymentservice.entity.Payment;
import com.swe.paymentservice.entity.PaymentStatus;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PaymentRepositoryIntegrationTest {

    @Autowired
    private PaymentRepository repository;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private EntityManager entityManager;

    @Test
    void shouldAllowOnlyOneActiveClaim() {
        Payment payment = transactions.execute(status ->
                repository.saveAndFlush(new Payment(
                        UUID.randomUUID(),
                        "TEST-" + UUID.randomUUID(),
                        Money.of(new BigDecimal("400.00"), "MAD")
                ))
        );

        assertNotNull(payment);

        Instant now = Instant.now();
        UUID firstToken = UUID.randomUUID();

        int first = transactions.execute(status ->
                repository.tryAcquireExecution(
                        payment.getId(),
                        firstToken,
                        now,
                        now.plusSeconds(60),
                        PaymentStatus.PENDING
                )
        );

        int second = transactions.execute(status ->
                repository.tryAcquireExecution(
                        payment.getId(),
                        UUID.randomUUID(),
                        now.plusSeconds(1),
                        now.plusSeconds(61),
                        PaymentStatus.PENDING
                )
        );

        assertEquals(1, first);
        assertEquals(0, second);
    }

    @Test
    void shouldAllowNewClaimAfterLeaseExpires() {
        Payment payment = transactions.execute(status ->
                repository.saveAndFlush(new Payment(
                        UUID.randomUUID(),
                        "TEST-" + UUID.randomUUID(),
                        Money.of(new BigDecimal("400.00"), "MAD")
                ))
        );

        assertNotNull(payment);

        Instant now = Instant.now();
        UUID firstToken = UUID.randomUUID();
        UUID secondToken = UUID.randomUUID();

        int first = transactions.execute(status ->
                repository.tryAcquireExecution(
                        payment.getId(),
                        firstToken,
                        now,
                        now.plusSeconds(60),
                        PaymentStatus.PENDING
                )
        );

        int second = transactions.execute(status ->
                repository.tryAcquireExecution(
                        payment.getId(),
                        secondToken,
                        now.plusSeconds(61),
                        now.plusSeconds(121),
                        PaymentStatus.PENDING
                )
        );

        assertEquals(1, first);
        assertEquals(1, second);
    }

    @Test
    void shouldRejectFinalizationByPreviousOwner() {
        Payment payment = transactions.execute(status ->
                repository.saveAndFlush(new Payment(
                        UUID.randomUUID(),
                        "TEST-" + UUID.randomUUID(),
                        Money.of(new BigDecimal("400.00"), "MAD")
                ))
        );

        assertNotNull(payment);

        Instant now = Instant.now();
        UUID firstToken = UUID.randomUUID();
        UUID secondToken = UUID.randomUUID();

        transactions.execute(status ->
                repository.tryAcquireExecution(
                        payment.getId(),
                        firstToken,
                        now,
                        now.plusSeconds(60),
                        PaymentStatus.PENDING
                )
        );

        int secondClaim = transactions.execute(status ->
                repository.tryAcquireExecution(
                        payment.getId(),
                        secondToken,
                        now.plusSeconds(61),
                        now.plusSeconds(121),
                        PaymentStatus.PENDING
                )
        );

        assertEquals(1, secondClaim);

        int staleFinalization = transactions.execute(status ->
                repository.markSucceededIfOwned(
                        payment.getId(),
                        firstToken,
                        "SIM-OLD",
                        now.plusSeconds(62),
                        PaymentStatus.PENDING,
                        PaymentStatus.SUCCEEDED
                )
        );

        assertEquals(0, staleFinalization);

        Payment persisted = transactions.execute(status -> {
            entityManager.clear();
            return repository.findById(payment.getId()).orElseThrow();
        });

        assertEquals(PaymentStatus.PENDING, persisted.getStatus());
        assertEquals(secondToken, persisted.getExecutionToken());
    }

    @Test
    void shouldAllowOnlyOneConcurrentClaim() throws Exception {
        Payment payment = transactions.execute(status ->
                repository.saveAndFlush(new Payment(
                        UUID.randomUUID(),
                        "TEST-" + UUID.randomUUID(),
                        Money.of(new BigDecimal("400.00"), "MAD")
                ))
        );

        assertNotNull(payment);

        Instant now = Instant.now();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Callable<Integer> claim = () -> {
                UUID token = UUID.randomUUID();

                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Start signal timed out");
                }

                return transactions.execute(status ->
                        repository.tryAcquireExecution(
                                payment.getId(),
                                token,
                                now,
                                now.plusSeconds(60),
                                PaymentStatus.PENDING
                        )
                );
            };

            Future<Integer> first = executor.submit(claim);
            Future<Integer> second = executor.submit(claim);

            assertEquals(true, ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            int firstResult = first.get(15, TimeUnit.SECONDS);
            int secondResult = second.get(15, TimeUnit.SECONDS);

            assertEquals(1, firstResult + secondResult);
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }
}