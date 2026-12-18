CREATE TABLE fee_rules (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    fixed_fee NUMERIC(19, 2) NOT NULL CHECK (fixed_fee > 0),
    agent_commission_rate NUMERIC(7, 4) NOT NULL CHECK (agent_commission_rate > 0 AND agent_commission_rate <= 1),
    mobile_percentage_rate NUMERIC(7, 4) NOT NULL CHECK (mobile_percentage_rate > 0 AND mobile_percentage_rate <= 1),
    mobile_minimum_fee NUMERIC(19, 2) NOT NULL CHECK (mobile_minimum_fee > 0),
    internet_tier_threshold NUMERIC(19, 2) NOT NULL CHECK (internet_tier_threshold > 0),
    internet_low_tier_fee NUMERIC(19, 2) NOT NULL CHECK (internet_low_tier_fee > 0),
    internet_high_tier_fee NUMERIC(19, 2) NOT NULL CHECK (internet_high_tier_fee > 0),
    updated_at TIMESTAMPTZ NOT NULL,
    CHECK (internet_high_tier_fee >= internet_low_tier_fee)
);

CREATE TABLE promotions (
    id UUID PRIMARY KEY,
    biller_code VARCHAR(64) NOT NULL,
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CHECK (ends_at > starts_at)
);

CREATE INDEX idx_promotions_biller_window ON promotions (biller_code, starts_at, ends_at);

CREATE TABLE fraud_limits (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    single_payment_minimum NUMERIC(19, 2) NOT NULL CHECK (single_payment_minimum > 0),
    single_payment_maximum NUMERIC(19, 2) NOT NULL CHECK (single_payment_maximum > 0),
    basic_daily_limit NUMERIC(19, 2) NOT NULL CHECK (basic_daily_limit > 0),
    verified_daily_limit NUMERIC(19, 2) NOT NULL CHECK (verified_daily_limit > 0),
    max_attempts INTEGER NOT NULL CHECK (max_attempts > 0),
    velocity_window_seconds BIGINT NOT NULL CHECK (velocity_window_seconds > 0),
    velocity_block_seconds BIGINT NOT NULL CHECK (velocity_block_seconds > 0),
    updated_at TIMESTAMPTZ NOT NULL,
    CHECK (single_payment_maximum >= single_payment_minimum)
);
