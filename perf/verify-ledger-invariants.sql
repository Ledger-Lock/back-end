-- Verifies zero negative balances, ledger-sum equality, and zero duplicate captures after load testing.
SELECT
    (SELECT count(*) FROM wallets WHERE available_balance < 0 OR held_balance < 0) AS negative_wallet_count,
    (
        SELECT count(*)
        FROM wallets w
        LEFT JOIN (
            SELECT
                wallet_id,
                COALESCE(SUM(CASE entry_type
                    WHEN 'TOP_UP' THEN amount
                    WHEN 'REFUND' THEN amount
                    WHEN 'AGENT_COMMISSION' THEN amount
                    WHEN 'HOLD' THEN -amount
                    WHEN 'RELEASE' THEN amount
                    WHEN 'COMMISSION_REVERSAL' THEN -amount
                    ELSE 0
                END), 0.00) AS ledger_available,
                COALESCE(SUM(CASE entry_type
                    WHEN 'HOLD' THEN amount
                    WHEN 'RELEASE' THEN -amount
                    WHEN 'CAPTURE' THEN -amount
                    ELSE 0
                END), 0.00) AS ledger_held
            FROM ledger_entries
            WHERE wallet_id IS NOT NULL
            GROUP BY wallet_id
        ) l ON l.wallet_id = w.id
        WHERE w.available_balance <> COALESCE(l.ledger_available, 0.00)
           OR w.held_balance <> COALESCE(l.ledger_held, 0.00)
    ) AS mismatched_wallet_count,
    (
        SELECT count(*)
        FROM (
            SELECT payment_reference
            FROM ledger_entries
            WHERE entry_type = 'CAPTURE'
            GROUP BY payment_reference
            HAVING count(*) > 1
        ) dup
    ) AS duplicate_capture_count;
