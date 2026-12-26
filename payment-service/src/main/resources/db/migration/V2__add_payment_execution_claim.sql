ALTER TABLE payments
    ADD COLUMN execution_token UUID,
    ADD COLUMN execution_lease_until TIMESTAMP WITH TIME ZONE;

CREATE INDEX idx_payments_execution_lease
    ON payments (execution_lease_until)
    WHERE status = 'PENDING';