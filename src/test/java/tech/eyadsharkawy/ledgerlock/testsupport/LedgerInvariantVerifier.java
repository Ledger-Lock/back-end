package tech.eyadsharkawy.ledgerlock.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Shared test verifier asserting database wallet and ledger invariants. */
@Component
public class LedgerInvariantVerifier {

  private final JdbcTemplate jdbcTemplate;

  /** Creates a verifier backed by {@link JdbcTemplate}. */
  public LedgerInvariantVerifier(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  /** Verifies global ledger invariants and per-wallet balances for all provided users. */
  public void verifyAll(Collection<UUID> userIds) {
    verifyGlobalInvariants();
    for (UUID userId : userIds) {
      UUID walletId =
          jdbcTemplate.queryForObject(
              "SELECT id FROM wallets WHERE user_id = ?", UUID.class, userId);
      assertThat(walletId).isNotNull();
      verifyWallet(walletId);
    }
  }

  /** Verifies global non-negative, balance-sum, and single-capture invariants. */
  public void verifyGlobalInvariants() {
    Map<String, Object> result =
        jdbcTemplate.queryForMap(
            """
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
                ) AS duplicate_capture_count
            """);

    assertThat(((Number) result.get("negative_wallet_count")).longValue()).isZero();
    assertThat(((Number) result.get("mismatched_wallet_count")).longValue()).isZero();
    assertThat(((Number) result.get("duplicate_capture_count")).longValue()).isZero();
  }

  /** Verifies balance-to-ledger and audit-log invariants for a single wallet. */
  public void verifyWallet(UUID walletId) {
    BigDecimal walletAvailable =
        jdbcTemplate.queryForObject(
            "SELECT available_balance FROM wallets WHERE id = ?", BigDecimal.class, walletId);
    BigDecimal walletHeld =
        jdbcTemplate.queryForObject(
            "SELECT held_balance FROM wallets WHERE id = ?", BigDecimal.class, walletId);

    assertThat(walletAvailable).isNotNegative();
    assertThat(walletHeld).isNotNegative();
    assertThat(walletAvailable).isEqualByComparingTo(availableBalanceFromLedger(walletId));
    assertThat(walletHeld).isEqualByComparingTo(heldBalanceFromLedger(walletId));

    Long ledgerCount =
        jdbcTemplate.queryForObject(
            "SELECT count(*) FROM ledger_entries WHERE wallet_id = ?", Long.class, walletId);
    Long auditCount =
        jdbcTemplate.queryForObject(
            """
            SELECT count(*) FROM audit_logs a
            WHERE a.action IN (
                'WALLET_TOP_UP',
                'WALLET_REFUND_CREDITED',
                'PAYMENT_HOLD_PLACED',
                'PAYMENT_HOLD_RELEASED',
                'PAYMENT_FUNDS_CAPTURED',
                'AGENT_COMMISSION_RECOGNIZED',
                'AGENT_COMMISSION_REVERSED'
            )
              AND EXISTS (
                  SELECT 1 FROM ledger_entries le
                  WHERE le.wallet_id = ?
                    AND le.payment_reference = a.entity_id
              )
            """,
            Long.class,
            walletId);
    assertThat(auditCount).isEqualTo(ledgerCount);
  }

  BigDecimal availableBalanceFromLedger(UUID walletId) {
    return jdbcTemplate.queryForObject(
        """
        SELECT COALESCE(SUM(CASE entry_type
            WHEN 'TOP_UP' THEN amount
            WHEN 'REFUND' THEN amount
            WHEN 'AGENT_COMMISSION' THEN amount
            WHEN 'HOLD' THEN -amount
            WHEN 'RELEASE' THEN amount
            WHEN 'COMMISSION_REVERSAL' THEN -amount
            ELSE 0
        END), 0.00)
        FROM ledger_entries
        WHERE wallet_id = ?
        """,
        BigDecimal.class,
        walletId);
  }

  BigDecimal heldBalanceFromLedger(UUID walletId) {
    return jdbcTemplate.queryForObject(
        """
        SELECT COALESCE(SUM(CASE entry_type
            WHEN 'HOLD' THEN amount
            WHEN 'RELEASE' THEN -amount
            WHEN 'CAPTURE' THEN -amount
            ELSE 0
        END), 0.00)
        FROM ledger_entries
        WHERE wallet_id = ?
        """,
        BigDecimal.class,
        walletId);
  }
}
