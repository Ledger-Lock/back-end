CREATE TABLE billers (
    id UUID PRIMARY KEY,
    code VARCHAR(30) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    protocol VARCHAR(20) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_billers_protocol CHECK (protocol IN (
        'REST_JSON',
        'SOAP_XML',
        'ASYNC_REST',
        'BATCH_CSV'
    ))
);

CREATE TABLE biller_services (
    id UUID PRIMARY KEY,
    biller_id UUID NOT NULL REFERENCES billers (id),
    service_code VARCHAR(40) NOT NULL,
    name VARCHAR(100) NOT NULL,
    category VARCHAR(32) NOT NULL,
    min_amount NUMERIC(19, 2) NOT NULL CHECK (min_amount > 0),
    max_amount NUMERIC(19, 2) NOT NULL CHECK (max_amount >= min_amount),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_biller_service UNIQUE (biller_id, service_code)
);

CREATE TABLE biller_input_fields (
    id UUID PRIMARY KEY,
    service_id UUID NOT NULL REFERENCES biller_services (id) ON DELETE CASCADE,
    name VARCHAR(50) NOT NULL,
    label VARCHAR(100) NOT NULL,
    pattern VARCHAR(200),
    required BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_service_field UNIQUE (service_id, name)
);

ALTER TABLE payments
    ADD CONSTRAINT fk_payments_service_id FOREIGN KEY (service_id) REFERENCES biller_services (id);

CREATE TABLE biller_callbacks (
    id UUID PRIMARY KEY,
    biller_code VARCHAR(30) NOT NULL,
    reference VARCHAR(100) NOT NULL,
    status VARCHAR(20) NOT NULL,
    payload VARCHAR(4000),
    dedupe_key VARCHAR(150) UNIQUE,
    is_duplicate BOOLEAN NOT NULL DEFAULT FALSE,
    received_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_biller_callbacks_reference
    ON biller_callbacks (reference);

CREATE TABLE netco_batch_items (
    id UUID PRIMARY KEY,
    reference VARCHAR(100) NOT NULL UNIQUE,
    account_number VARCHAR(50) NOT NULL,
    amount NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    status VARCHAR(20) NOT NULL,
    batch_file VARCHAR(200),
    error_code VARCHAR(50),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_netco_batch_items_status CHECK (status IN (
        'QUEUED',
        'SENT',
        'PAID',
        'FAILED'
    ))
);

CREATE INDEX idx_netco_batch_items_status_created
    ON netco_batch_items (status, created_at);
