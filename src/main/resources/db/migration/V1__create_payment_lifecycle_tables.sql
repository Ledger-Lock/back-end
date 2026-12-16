CREATE TABLE payments (
    id UUID PRIMARY KEY,
    payment_reference VARCHAR(64) NOT NULL UNIQUE,
    idempotency_key VARCHAR(128) NOT NULL UNIQUE,
    payer_user_id UUID, -- FK to users added in accounts migration
    initiated_by_user_id UUID, -- FK to users added in accounts migration
    service_id UUID, -- FK to biller_services added in catalog migration
    customer_identifier VARCHAR(128),
    bill_amount NUMERIC(19, 2) NOT NULL DEFAULT 0.00 CHECK (bill_amount >= 0),
    service_fee NUMERIC(19, 2) NOT NULL DEFAULT 0.00 CHECK (service_fee >= 0),
    total_amount NUMERIC(19, 2) NOT NULL DEFAULT 0.00 CHECK (total_amount >= 0),
    agent_commission NUMERIC(19, 2) NOT NULL DEFAULT 0.00 CHECK (agent_commission >= 0),
    status VARCHAR(32) NOT NULL,
    biller_transaction_id VARCHAR(128),
    retry_count INTEGER NOT NULL DEFAULT 0 CHECK (retry_count >= 0),
    next_retry_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT chk_payments_status CHECK (status IN (
        'INITIATED',
        'FUNDS_HELD',
        'REJECTED',
        'SENT_TO_BILLER',
        'COMPLETED',
        'FAILED',
        'UNKNOWN',
        'REFUNDED'
    ))
);

CREATE TABLE payment_state_history (
    id UUID PRIMARY KEY,
    payment_id UUID NOT NULL REFERENCES payments (id),
    from_status VARCHAR(32) NOT NULL,
    to_status VARCHAR(32) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    transitioned_at TIMESTAMPTZ NOT NULL,
    sequence_number INTEGER NOT NULL CHECK (sequence_number > 0),
    CONSTRAINT chk_payment_history_from_status CHECK (from_status IN (
        'INITIATED',
        'FUNDS_HELD',
        'REJECTED',
        'SENT_TO_BILLER',
        'COMPLETED',
        'FAILED',
        'UNKNOWN',
        'REFUNDED'
    )),
    CONSTRAINT chk_payment_history_to_status CHECK (to_status IN (
        'INITIATED',
        'FUNDS_HELD',
        'REJECTED',
        'SENT_TO_BILLER',
        'COMPLETED',
        'FAILED',
        'UNKNOWN',
        'REFUNDED'
    )),
    CONSTRAINT uq_payment_state_history_payment_sequence UNIQUE (payment_id, sequence_number)
);

CREATE INDEX idx_payment_state_history_payment_id_sequence
    ON payment_state_history (payment_id, sequence_number);
