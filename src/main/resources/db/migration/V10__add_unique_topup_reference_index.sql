CREATE UNIQUE INDEX uq_ledger_topup_reference
    ON ledger_entries (payment_reference)
    WHERE entry_type = 'TOP_UP' AND payment_reference LIKE 'TOPUP:%';
