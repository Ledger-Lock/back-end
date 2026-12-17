-- Seeds 1,500 VERIFIED customer accounts with funded wallets and matching TOP_UP ledger entries.
-- 1,500 users ensure 6,000 payments over 60s (~4 attempts/user) stay below the 5-per-60s velocity limit.
DO $$
DECLARE
    i INT;
    uid UUID;
    wid UUID;
    lid UUID;
    aid UUID;
BEGIN
    FOR i IN 1..1500 LOOP
        uid := ('10000000-0000-0000-0000-' || lpad(i::text, 12, '0'))::uuid;
        wid := ('20000000-0000-0000-0000-' || lpad(i::text, 12, '0'))::uuid;
        lid := ('30000000-0000-0000-0000-' || lpad(i::text, 12, '0'))::uuid;
        aid := ('40000000-0000-0000-0000-' || lpad(i::text, 12, '0'))::uuid;

        INSERT INTO users (id, role, verification_level, active, manually_blocked, created_at)
        VALUES (uid, 'CUSTOMER', 'VERIFIED', TRUE, FALSE, NOW())
        ON CONFLICT (id) DO NOTHING;

        INSERT INTO wallets (id, user_id, currency, available_balance, held_balance, version, updated_at)
        VALUES (wid, uid, 'EGP', 1000000.00, 0.00, 0, NOW())
        ON CONFLICT (user_id) DO NOTHING;

        INSERT INTO ledger_entries (
            id, wallet_id, account_code, entry_type, amount, payment_reference,
            reason, available_after, held_after, created_at
        )
        VALUES (
            lid, wid, NULL, 'TOP_UP', 1000000.00, 'LOAD-TOPUP-' || i,
            'Load test seed balance', 1000000.00, 0.00, NOW()
        )
        ON CONFLICT DO NOTHING;

        INSERT INTO audit_logs (id, actor_id, action, entity_type, entity_id, reason, created_at)
        VALUES (
            aid, uid, 'WALLET_TOP_UP', 'WALLET', 'LOAD-TOPUP-' || i,
            'Load test seed balance', NOW()
        )
        ON CONFLICT (id) DO NOTHING;
    END LOOP;
END $$;
