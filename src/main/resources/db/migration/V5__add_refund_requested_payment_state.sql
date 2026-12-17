ALTER TABLE payments
    DROP CONSTRAINT chk_payments_status,
    ADD CONSTRAINT chk_payments_status CHECK (status IN (
        'INITIATED',
        'FUNDS_HELD',
        'REJECTED',
        'SENT_TO_BILLER',
        'COMPLETED',
        'FAILED',
        'UNKNOWN',
        'REFUND_REQUESTED',
        'REFUNDED'
    ));

ALTER TABLE payment_state_history
    DROP CONSTRAINT chk_payment_history_from_status,
    ADD CONSTRAINT chk_payment_history_from_status CHECK (from_status IN (
        'INITIATED',
        'FUNDS_HELD',
        'REJECTED',
        'SENT_TO_BILLER',
        'COMPLETED',
        'FAILED',
        'UNKNOWN',
        'REFUND_REQUESTED',
        'REFUNDED'
    )),
    DROP CONSTRAINT chk_payment_history_to_status,
    ADD CONSTRAINT chk_payment_history_to_status CHECK (to_status IN (
        'INITIATED',
        'FUNDS_HELD',
        'REJECTED',
        'SENT_TO_BILLER',
        'COMPLETED',
        'FAILED',
        'UNKNOWN',
        'REFUND_REQUESTED',
        'REFUNDED'
    ));
