ALTER TABLE ledger_entries
    ADD CONSTRAINT chk_ledger_entry_account_type CHECK (
        (
            wallet_id IS NOT NULL
            AND account_code IS NULL
            AND entry_type IN (
                'TOP_UP',
                'HOLD',
                'RELEASE',
                'CAPTURE',
                'AGENT_COMMISSION',
                'COMMISSION_REVERSAL',
                'REFUND'
            )
        )
        OR
        (
            wallet_id IS NULL
            AND account_code IS NOT NULL
            AND entry_type IN (
                'FEE_REVENUE',
                'AGENT_COMMISSION',
                'COMMISSION_REVERSAL',
                'COMMISSION_RECOVERY',
                'REFUND'
            )
        )
    );
