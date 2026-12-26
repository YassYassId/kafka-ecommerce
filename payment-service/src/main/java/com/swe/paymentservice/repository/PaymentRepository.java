package com.swe.paymentservice.repository;

import com.swe.paymentservice.entity.Payment;
import com.swe.paymentservice.entity.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    Optional<Payment> findByBusinessKey(String businessKey);

    Optional<Payment> findByOrderId(UUID orderId);

    @Modifying
    @Query("""
    UPDATE Payment p
    SET p.executionToken = :token,
        p.executionLeaseUntil = :leaseUntil,
        p.updatedAt = :now
    WHERE p.id = :paymentId
      AND p.status = :pendingStatus
      AND (
          p.executionLeaseUntil IS NULL
          OR p.executionLeaseUntil <= :now
      )
    """)
    int tryAcquireExecution(
            @Param("paymentId") UUID paymentId,
            @Param("token") UUID token,
            @Param("now") Instant now,
            @Param("leaseUntil") Instant leaseUntil,
            @Param("pendingStatus") PaymentStatus pendingStatus
    );

    @Modifying
    @Query("""
    UPDATE Payment p
    SET p.status = :succeededStatus,
        p.providerReference = :providerReference,
        p.failureCode = NULL,
        p.executionToken = NULL,
        p.executionLeaseUntil = NULL,
        p.updatedAt = :now
    WHERE p.id = :paymentId
      AND p.status = :pendingStatus
      AND p.executionToken = :token
      AND p.executionLeaseUntil > :now
    """)
    int markSucceededIfOwned(
            @Param("paymentId") UUID paymentId,
            @Param("token") UUID token,
            @Param("providerReference") String providerReference,
            @Param("now") Instant now,
            @Param("pendingStatus") PaymentStatus pendingStatus,
            @Param("succeededStatus") PaymentStatus succeededStatus
    );

    @Modifying
    @Query("""
    UPDATE Payment p
    SET p.status = :failedStatus,
        p.failureCode = :failureCode,
        p.providerReference = NULL,
        p.executionToken = NULL,
        p.executionLeaseUntil = NULL,
        p.updatedAt = :now
    WHERE p.id = :paymentId
      AND p.status = :pendingStatus
      AND p.executionToken = :token
      AND p.executionLeaseUntil > :now
    """)
    int markFailedIfOwned(
            @Param("paymentId") UUID paymentId,
            @Param("token") UUID token,
            @Param("failureCode") String failureCode,
            @Param("now") Instant now,
            @Param("pendingStatus") PaymentStatus pendingStatus,
            @Param("failedStatus") PaymentStatus failedStatus
    );
}
