CREATE INDEX idx_ledger_entries_payment_reference
    ON ledger_entries (payment_reference, created_at);
