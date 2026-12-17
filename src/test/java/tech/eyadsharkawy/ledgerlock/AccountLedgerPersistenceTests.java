package tech.eyadsharkawy.ledgerlock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tech.eyadsharkawy.ledgerlock.accounts.AccountProfile;
import tech.eyadsharkawy.ledgerlock.accounts.AccountRole;
import tech.eyadsharkawy.ledgerlock.accounts.AccountsService;
import tech.eyadsharkawy.ledgerlock.accounts.WalletSnapshot;
import tech.eyadsharkawy.ledgerlock.accounts.domain.InsufficientFundsException;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class AccountLedgerPersistenceTests {

  @Autowired private AccountsService accountsService;

  @Autowired private JdbcTemplate jdbcTemplate;

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void persistsWalletMovementsAndAuditRecordsAtomically() {
    UUID userId = UUID.randomUUID();
    authenticate(userId, "ROLE_CUSTOMER");
    AccountProfile profile =
        accountsService.registerAccount(userId, AccountRole.CUSTOMER, VerificationLevel.BASIC);

    accountsService.creditTopUp(userId, new BigDecimal("100.00"), "TOPUP-1", "Cash deposit");
    accountsService.placeHold(userId, new BigDecimal("40.00"), "PAY-1", "Reserve bill amount");
    accountsService.captureHold(userId, new BigDecimal("40.00"), "PAY-1", "Biller confirmed");

    WalletSnapshot wallet = accountsService.getWallet(userId);
    assertEquals(VerificationLevel.BASIC, profile.verificationLevel());
    assertEquals(new BigDecimal("60.00"), wallet.availableBalance());
    assertEquals(new BigDecimal("0.00"), wallet.heldBalance());
    assertEquals(wallet.availableBalance(), availableBalanceFromLedger(wallet.id()));
    assertEquals(wallet.heldBalance(), heldBalanceFromLedger(wallet.id()));
    assertEquals(3L, count("ledger_entries", "wallet_id", wallet.id()));
    assertEquals(4L, auditCount(userId));
    assertEquals(
        1L,
        jdbcTemplate.queryForObject(
            "select count(*) from audit_logs where actor_id = ? and action = 'WALLET_TOP_UP' "
                + "and entity_type = 'WALLET'",
            Long.class,
            userId));
  }

  @Test
  void enforcesDatabaseImmutabilityTriggersOnLedgerAndAuditLogs() {
    UUID userId = UUID.randomUUID();
    authenticate(userId, "ROLE_CUSTOMER");
    accountsService.registerAccount(userId, AccountRole.CUSTOMER, VerificationLevel.BASIC);
    accountsService.creditTopUp(userId, new BigDecimal("50.00"), "TOPUP-IMMUT", "Deposit");

    assertThrows(
        DataAccessException.class,
        () ->
            jdbcTemplate.update(
                "update ledger_entries set amount = 999.00 where payment_reference = ?",
                "TOPUP-IMMUT"));
    assertThrows(
        DataAccessException.class,
        () ->
            jdbcTemplate.update(
                "delete from ledger_entries where payment_reference = ?", "TOPUP-IMMUT"));
    assertThrows(
        DataAccessException.class,
        () ->
            jdbcTemplate.update(
                "update audit_logs set reason = 'tampered' where actor_id = ?", userId));
    assertThrows(
        DataAccessException.class,
        () -> jdbcTemplate.update("delete from audit_logs where actor_id = ?", userId));
  }

  @Test
  void rejectsLedgerEntryTypesThatDoNotMatchTheAccountKind() {
    UUID invalidSystemEntryId = UUID.randomUUID();
    String invalidSystemReference = "LEDGER-TYPE-" + UUID.randomUUID();
    assertThrows(
        DataAccessException.class,
        () ->
            jdbcTemplate.update(
                "insert into ledger_entries (id, wallet_id, account_code, entry_type, amount, "
                    + "payment_reference, reason, available_after, held_after, created_at) "
                    + "values (?, null, ?, 'TOP_UP', 1.00, ?, 'Invalid account posting', null, null, now())",
                invalidSystemEntryId,
                "PLATFORM_FEE_REVENUE",
                invalidSystemReference));

    UUID userId = UUID.randomUUID();
    authenticate(userId, "ROLE_CUSTOMER");
    accountsService.registerAccount(userId, AccountRole.CUSTOMER, VerificationLevel.BASIC);
    UUID walletId = accountsService.getWallet(userId).id();
    UUID invalidWalletEntryId = UUID.randomUUID();
    String invalidWalletReference = "LEDGER-WALLET-TYPE-" + UUID.randomUUID();
    assertThrows(
        DataAccessException.class,
        () ->
            jdbcTemplate.update(
                "insert into ledger_entries (id, wallet_id, account_code, entry_type, amount, "
                    + "payment_reference, reason, available_after, held_after, created_at) "
                    + "values (?, ?, null, 'FEE_REVENUE', 1.00, ?, 'Invalid wallet posting', 0.00, 0.00, now())",
                invalidWalletEntryId,
                walletId,
                invalidWalletReference));
  }

  @Test
  void rejectsOverspendingAndPersistsNoPartialMovement() {
    UUID userId = UUID.randomUUID();
    authenticate(userId, "ROLE_CUSTOMER");
    accountsService.registerAccount(userId, AccountRole.CUSTOMER, VerificationLevel.BASIC);
    WalletSnapshot before = accountsService.getWallet(userId);

    assertThrows(
        InsufficientFundsException.class,
        () -> accountsService.placeHold(userId, BigDecimal.ONE, "PAY-EMPTY", "No funds"));

    WalletSnapshot after = accountsService.getWallet(userId);
    assertEquals(before.availableBalance(), after.availableBalance());
    assertEquals(before.heldBalance(), after.heldBalance());
    assertEquals(0L, count("ledger_entries", "wallet_id", before.id()));
  }

  private void authenticate(UUID actorId, String role) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                actorId.toString(), "test", java.util.List.of(() -> role)));
  }

  private long count(String table, String column, UUID value) {
    Long result =
        jdbcTemplate.queryForObject(
            "select count(*) from " + table + " where " + column + " = ?", Long.class, value);
    return result == null ? 0L : result;
  }

  private long auditCount(UUID actorId) {
    Long result =
        jdbcTemplate.queryForObject(
            "select count(*) from audit_logs where actor_id = ?", Long.class, actorId);
    return result == null ? 0L : result;
  }

  private BigDecimal availableBalanceFromLedger(UUID walletId) {
    return jdbcTemplate.queryForObject(
        "select coalesce(sum(case entry_type "
            + "when 'TOP_UP' then amount when 'REFUND' then amount "
            + "when 'AGENT_COMMISSION' then amount when 'HOLD' then -amount "
            + "when 'RELEASE' then amount when 'COMMISSION_REVERSAL' then -amount "
            + "else 0 end), 0.00) from ledger_entries where wallet_id = ?",
        BigDecimal.class,
        walletId);
  }

  private BigDecimal heldBalanceFromLedger(UUID walletId) {
    return jdbcTemplate.queryForObject(
        "select coalesce(sum(case entry_type "
            + "when 'HOLD' then amount when 'RELEASE' then -amount "
            + "when 'CAPTURE' then -amount else 0 end), 0.00) "
            + "from ledger_entries where wallet_id = ?",
        BigDecimal.class,
        walletId);
  }
}
