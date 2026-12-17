CREATE TABLE users (
    id UUID PRIMARY KEY,
    role VARCHAR(16) NOT NULL CHECK (role IN ('CUSTOMER', 'AGENT', 'SUPPORT', 'ADMIN')),
    verification_level VARCHAR(16) NOT NULL CHECK (verification_level IN ('BASIC', 'VERIFIED')),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    manually_blocked BOOLEAN NOT NULL DEFAULT FALSE,
    velocity_blocked_until TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL
);

INSERT INTO users (id, role, verification_level, active, manually_blocked, created_at)
VALUES (
    '00000000-0000-0000-0000-000000000001',
    'ADMIN',
    'VERIFIED',
    TRUE,
    FALSE,
    CURRENT_TIMESTAMP
);

CREATE TABLE wallets (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL UNIQUE REFERENCES users (id),
    currency VARCHAR(3) NOT NULL DEFAULT 'EGP' CHECK (currency = 'EGP'),
    available_balance NUMERIC(19, 2) NOT NULL DEFAULT 0.00 CHECK (available_balance >= 0),
    held_balance NUMERIC(19, 2) NOT NULL DEFAULT 0.00 CHECK (held_balance >= 0),
    version BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE ledger_entries (
    id UUID PRIMARY KEY,
    wallet_id UUID REFERENCES wallets (id),
    account_code VARCHAR(96),
    entry_type VARCHAR(32) NOT NULL CHECK (entry_type IN (
        'TOP_UP', 'HOLD', 'RELEASE', 'CAPTURE', 'FEE_REVENUE',
        'AGENT_COMMISSION', 'COMMISSION_REVERSAL', 'COMMISSION_RECOVERY', 'REFUND'
    )),
    amount NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    payment_reference VARCHAR(64) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    available_after NUMERIC(19, 2) CHECK (available_after >= 0),
    held_after NUMERIC(19, 2) CHECK (held_after >= 0),
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_ledger_account_snapshot CHECK (
        (wallet_id IS NOT NULL AND account_code IS NULL
            AND available_after IS NOT NULL AND held_after IS NOT NULL)
        OR (wallet_id IS NULL AND account_code IS NOT NULL
            AND available_after IS NULL AND held_after IS NULL)
    )
);

CREATE INDEX idx_ledger_entries_wallet_created
    ON ledger_entries (wallet_id, created_at, id) WHERE wallet_id IS NOT NULL;
CREATE UNIQUE INDEX uq_ledger_payment_movement
    ON ledger_entries (wallet_id, payment_reference, entry_type) WHERE wallet_id IS NOT NULL;
CREATE UNIQUE INDEX uq_ledger_account_movement
    ON ledger_entries (account_code, payment_reference, entry_type) WHERE account_code IS NOT NULL;

CREATE TABLE agent_commission_recoveries (
    id UUID PRIMARY KEY,
    agent_user_id UUID NOT NULL REFERENCES users (id),
    payment_reference VARCHAR(64) NOT NULL UNIQUE,
    original_amount NUMERIC(19, 2) NOT NULL CHECK (original_amount > 0),
    remaining_amount NUMERIC(19, 2) NOT NULL CHECK (remaining_amount >= 0),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_agent_commission_recovery_open
    ON agent_commission_recoveries (agent_user_id, created_at)
    WHERE remaining_amount > 0;

CREATE TABLE audit_logs (
    id UUID PRIMARY KEY,
    actor_id UUID NOT NULL REFERENCES users (id),
    action VARCHAR(64) NOT NULL,
    entity_type VARCHAR(64) NOT NULL,
    entity_id VARCHAR(128) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_audit_logs_actor_created ON audit_logs (actor_id, created_at);

ALTER TABLE payments
    ADD CONSTRAINT fk_payments_payer_user FOREIGN KEY (payer_user_id) REFERENCES users (id),
    ADD CONSTRAINT fk_payments_initiated_by_user FOREIGN KEY (initiated_by_user_id) REFERENCES users (id);

CREATE INDEX idx_payments_payer_status_created
    ON payments (payer_user_id, status, created_at);
CREATE INDEX idx_payments_initiator_created
    ON payments (initiated_by_user_id, created_at);

CREATE TABLE payment_intents (
    payment_id UUID PRIMARY KEY REFERENCES payments (id),
    payer_user_id UUID NOT NULL REFERENCES users (id),
    initiated_by_user_id UUID NOT NULL REFERENCES users (id),
    biller_code VARCHAR(32) NOT NULL,
    service_category VARCHAR(32) NOT NULL CHECK (
        service_category IN ('ELECTRICITY', 'WATER', 'MOBILE_TOPUP', 'INTERNET')
    ),
    customer_identifier VARCHAR(128) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_payment_intents_payer ON payment_intents (payer_user_id, payment_id);
CREATE INDEX idx_payment_intents_initiator ON payment_intents (initiated_by_user_id, payment_id);

CREATE FUNCTION reject_immutable_record_mutation() RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'Rows in % are immutable', TG_TABLE_NAME;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_ledger_entries_immutable
    BEFORE UPDATE OR DELETE ON ledger_entries
    FOR EACH ROW EXECUTE FUNCTION reject_immutable_record_mutation();

CREATE TRIGGER trg_audit_logs_immutable
    BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION reject_immutable_record_mutation();

CREATE TRIGGER trg_payment_history_immutable
    BEFORE UPDATE OR DELETE ON payment_state_history
    FOR EACH ROW EXECUTE FUNCTION reject_immutable_record_mutation();
