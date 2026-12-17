CREATE TABLE notifications (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users (id),
    payment_reference VARCHAR(64) NOT NULL,
    event_type VARCHAR(32) NOT NULL,
    channel VARCHAR(16) NOT NULL CHECK (channel IN ('SMS', 'PUSH', 'EMAIL')),
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'SENT', 'UNDELIVERED')),
    attempt_count INTEGER NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
    next_retry_at TIMESTAMPTZ,
    last_error VARCHAR(500),
    payload VARCHAR(1000) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_notifications_payment_event_channel
        UNIQUE (payment_reference, event_type, channel)
);

CREATE INDEX idx_notifications_pending_retry
    ON notifications (status, next_retry_at)
    WHERE status = 'PENDING';

CREATE TABLE reconciliation_reports (
    id UUID PRIMARY KEY,
    biller_id UUID NOT NULL REFERENCES billers (id),
    biller_code VARCHAR(32) NOT NULL,
    settlement_date DATE NOT NULL,
    total_biller_records INTEGER NOT NULL CHECK (total_biller_records >= 0),
    matched_count INTEGER NOT NULL CHECK (matched_count >= 0),
    discrepancy_count INTEGER NOT NULL CHECK (discrepancy_count >= 0),
    discrepancies JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_reconciliation_reports_biller_date
    ON reconciliation_reports (biller_code, settlement_date, created_at DESC);
