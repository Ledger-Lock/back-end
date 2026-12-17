package tech.eyadsharkawy.ledgerlock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import tech.eyadsharkawy.ledgerlock.accounts.AccountProfile;
import tech.eyadsharkawy.ledgerlock.accounts.AccountRole;
import tech.eyadsharkawy.ledgerlock.accounts.AccountsService;
import tech.eyadsharkawy.ledgerlock.accounts.DuplicateAccountException;
import tech.eyadsharkawy.ledgerlock.accounts.WalletSnapshot;
import tech.eyadsharkawy.ledgerlock.accounts.domain.InsufficientFundsException;
import tech.eyadsharkawy.ledgerlock.accounts.domain.LedgerEntry;
import tech.eyadsharkawy.ledgerlock.accounts.domain.LedgerEntryType;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AccountLedgerPersistenceTests {

  @Autowired private AccountsService accountsService;

  @Autowired private JdbcTemplate jdbcTemplate;

  @Autowired private PasswordEncoder passwordEncoder;

  @Autowired private MockMvc mockMvc;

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

  @Test
  void rejectsDuplicateHoldAndLeavesWalletAndLedgerUnchanged() {
    UUID userId = UUID.randomUUID();
    authenticate(userId, "ROLE_CUSTOMER");
    accountsService.registerAccount(userId, AccountRole.CUSTOMER, VerificationLevel.BASIC);
    accountsService.creditTopUp(userId, new BigDecimal("100.00"), "TOPUP-DUP", "Deposit");
    accountsService.placeHold(userId, new BigDecimal("40.00"), "PAY-DUP", "Initial hold");

    WalletSnapshot before = accountsService.getWallet(userId);
    long ledgerCountBefore = count("ledger_entries", "wallet_id", before.id());
    BigDecimal holdAmount = new BigDecimal("40.00");

    assertThrows(
        IllegalStateException.class,
        () -> accountsService.placeHold(userId, holdAmount, "PAY-DUP", "Duplicate hold"));

    WalletSnapshot after = accountsService.getWallet(userId);
    assertEquals(before.availableBalance(), after.availableBalance());
    assertEquals(before.heldBalance(), after.heldBalance());
    assertEquals(ledgerCountBefore, count("ledger_entries", "wallet_id", before.id()));
  }

  @Test
  void rejectsReleaseWithoutMatchingHoldAndLeavesWalletAndLedgerUnchanged() {
    UUID userId = UUID.randomUUID();
    authenticate(userId, "ROLE_CUSTOMER");
    accountsService.registerAccount(userId, AccountRole.CUSTOMER, VerificationLevel.BASIC);
    accountsService.creditTopUp(userId, new BigDecimal("100.00"), "TOPUP-NOHOLD", "Deposit");
    accountsService.placeHold(userId, new BigDecimal("40.00"), "PAY-OTHER", "Other hold");

    WalletSnapshot before = accountsService.getWallet(userId);
    long ledgerCountBefore = count("ledger_entries", "wallet_id", before.id());
    BigDecimal releaseAmount = new BigDecimal("40.00");

    assertThrows(
        IllegalStateException.class,
        () -> accountsService.releaseHold(userId, releaseAmount, "PAY-MISSING", "No hold"));

    WalletSnapshot after = accountsService.getWallet(userId);
    assertEquals(before.availableBalance(), after.availableBalance());
    assertEquals(before.heldBalance(), after.heldBalance());
    assertEquals(ledgerCountBefore, count("ledger_entries", "wallet_id", before.id()));
  }

  @Test
  void rejectsReleaseAndCaptureWithMismatchedHoldAmount() {
    UUID userId = UUID.randomUUID();
    authenticate(userId, "ROLE_CUSTOMER");
    accountsService.registerAccount(userId, AccountRole.CUSTOMER, VerificationLevel.BASIC);
    accountsService.creditTopUp(userId, new BigDecimal("100.00"), "TOPUP-MISMATCH", "Deposit");
    accountsService.placeHold(userId, new BigDecimal("40.00"), "PAY-MISMATCH", "Initial hold");

    WalletSnapshot before = accountsService.getWallet(userId);
    long ledgerCountBefore = count("ledger_entries", "wallet_id", before.id());
    BigDecimal wrongAmount = new BigDecimal("30.00");

    assertThrows(
        IllegalArgumentException.class,
        () -> accountsService.releaseHold(userId, wrongAmount, "PAY-MISMATCH", "Wrong release"));
    assertThrows(
        IllegalArgumentException.class,
        () -> accountsService.captureHold(userId, wrongAmount, "PAY-MISMATCH", "Wrong capture"));

    WalletSnapshot after = accountsService.getWallet(userId);
    assertEquals(before.availableBalance(), after.availableBalance());
    assertEquals(before.heldBalance(), after.heldBalance());
    assertEquals(ledgerCountBefore, count("ledger_entries", "wallet_id", before.id()));
  }

  @Test
  void rejectsReleaseAfterCaptureAndCaptureAfterRelease() {
    UUID userId = UUID.randomUUID();
    authenticate(userId, "ROLE_CUSTOMER");
    accountsService.registerAccount(userId, AccountRole.CUSTOMER, VerificationLevel.BASIC);
    accountsService.creditTopUp(userId, new BigDecimal("200.00"), "TOPUP-SETTLE", "Deposit");

    BigDecimal amount = new BigDecimal("50.00");
    accountsService.placeHold(userId, amount, "PAY-CAP", "Hold for capture");
    accountsService.captureHold(userId, amount, "PAY-CAP", "Captured");

    WalletSnapshot afterCapture = accountsService.getWallet(userId);
    long countAfterCapture = count("ledger_entries", "wallet_id", afterCapture.id());
    assertThrows(
        IllegalStateException.class,
        () -> accountsService.releaseHold(userId, amount, "PAY-CAP", "Release after capture"));
    assertEquals(afterCapture, accountsService.getWallet(userId));
    assertEquals(countAfterCapture, count("ledger_entries", "wallet_id", afterCapture.id()));

    accountsService.placeHold(userId, amount, "PAY-REL", "Hold for release");
    accountsService.releaseHold(userId, amount, "PAY-REL", "Released");

    WalletSnapshot afterRelease = accountsService.getWallet(userId);
    long countAfterRelease = count("ledger_entries", "wallet_id", afterRelease.id());
    assertThrows(
        IllegalStateException.class,
        () -> accountsService.captureHold(userId, amount, "PAY-REL", "Capture after release"));
    assertEquals(afterRelease, accountsService.getWallet(userId));
    assertEquals(countAfterRelease, count("ledger_entries", "wallet_id", afterRelease.id()));
  }

  @Test
  void returnsChronologicalLedgerHistoryForWalletAndEmptyListWhenNoMovements() {
    UUID userId = UUID.randomUUID();
    authenticate(userId, "ROLE_CUSTOMER");
    accountsService.registerAccount(userId, AccountRole.CUSTOMER, VerificationLevel.BASIC);

    assertEquals(List.of(), accountsService.getLedgerHistory(userId));

    accountsService.creditTopUp(userId, new BigDecimal("100.00"), "TOPUP-HIST", "Deposit");
    accountsService.placeHold(userId, new BigDecimal("35.00"), "PAY-HIST", "Hold");
    accountsService.releaseHold(userId, new BigDecimal("35.00"), "PAY-HIST", "Released");

    List<LedgerEntry> history = accountsService.getLedgerHistory(userId);
    assertEquals(3, history.size());
    assertEquals(LedgerEntryType.TOP_UP, history.get(0).type());
    assertEquals(LedgerEntryType.HOLD, history.get(1).type());
    assertEquals(LedgerEntryType.RELEASE, history.get(2).type());
    assertEquals("TOPUP-HIST", history.get(0).paymentReference());
    assertEquals("PAY-HIST", history.get(1).paymentReference());
    assertEquals("PAY-HIST", history.get(2).paymentReference());
  }

  @Test
  void throwsNoSuchElementExceptionWhenGettingLedgerHistoryForMissingWallet() {
    UUID missingUserId = UUID.randomUUID();
    assertThrows(
        NoSuchElementException.class, () -> accountsService.getLedgerHistory(missingUserId));
  }

  @Test
  void deactivatesAndActivatesAccountWithAuditRecordsAndRejectsMissingAccount() {
    UUID userId = UUID.randomUUID();
    authenticate(userId, "ROLE_CUSTOMER");
    accountsService.registerAccount(userId, AccountRole.CUSTOMER, VerificationLevel.BASIC);

    UUID supportId = UUID.randomUUID();
    authenticate(supportId, "ROLE_SUPPORT");
    accountsService.registerAccount(supportId, AccountRole.SUPPORT, VerificationLevel.VERIFIED);

    AccountProfile deactivated = accountsService.deactivateAccount(userId, "Account suspended");
    assertFalse(deactivated.active());
    assertFalse(accountsService.getAccount(userId).active());

    AccountProfile activated = accountsService.activateAccount(userId, "Account reinstated");
    assertTrue(activated.active());
    assertTrue(accountsService.getAccount(userId).active());

    assertEquals(
        1L,
        jdbcTemplate.queryForObject(
            "select count(*) from audit_logs where actor_id = ? and action = 'ACCOUNT_DEACTIVATED'",
            Long.class,
            supportId));
    assertEquals(
        1L,
        jdbcTemplate.queryForObject(
            "select count(*) from audit_logs where actor_id = ? and action = 'ACCOUNT_ACTIVATED'",
            Long.class,
            supportId));

    UUID missingUserId = UUID.randomUUID();
    assertThrows(
        NoSuchElementException.class,
        () -> accountsService.activateAccount(missingUserId, "Missing"));
    assertThrows(
        NoSuchElementException.class,
        () -> accountsService.deactivateAccount(missingUserId, "Missing"));
  }

  @Test
  void blocksNewWalletOperationsForInactiveAccountsWhileAllowingSettlementAndRefund() {
    UUID userId = UUID.randomUUID();
    authenticate(userId, "ROLE_CUSTOMER");
    accountsService.registerAccount(userId, AccountRole.CUSTOMER, VerificationLevel.BASIC);
    accountsService.creditTopUp(userId, new BigDecimal("200.00"), "TOPUP-INACT", "Deposit");
    accountsService.placeHold(userId, new BigDecimal("50.00"), "PAY-REL-INACT", "Hold 1");
    accountsService.placeHold(userId, new BigDecimal("40.00"), "PAY-CAP-INACT", "Hold 2");

    UUID supportId = UUID.randomUUID();
    authenticate(supportId, "ROLE_SUPPORT");
    accountsService.registerAccount(supportId, AccountRole.SUPPORT, VerificationLevel.VERIFIED);
    accountsService.deactivateAccount(userId, "Suspended");
    authenticate(userId, "ROLE_CUSTOMER");
    WalletSnapshot before = accountsService.getWallet(userId);
    long countBefore = count("ledger_entries", "wallet_id", before.id());
    BigDecimal amount = new BigDecimal("10.00");

    assertThrows(
        IllegalStateException.class,
        () -> accountsService.creditTopUp(userId, amount, "TOPUP-BLOCKED", "Blocked"));
    assertThrows(
        IllegalStateException.class,
        () -> accountsService.placeHold(userId, amount, "PAY-BLOCKED-1", "Blocked"));
    assertThrows(
        IllegalStateException.class,
        () -> accountsService.tryPlaceHold(userId, amount, "PAY-BLOCKED-2", "Blocked"));

    assertEquals(before, accountsService.getWallet(userId));
    assertEquals(countBefore, count("ledger_entries", "wallet_id", before.id()));

    accountsService.releaseHold(userId, new BigDecimal("50.00"), "PAY-REL-INACT", "Release");
    accountsService.captureHold(userId, new BigDecimal("40.00"), "PAY-CAP-INACT", "Capture");
    accountsService.creditRefund(userId, new BigDecimal("40.00"), "PAY-CAP-INACT", "Refund");

    WalletSnapshot after = accountsService.getWallet(userId);
    assertEquals(new BigDecimal("200.00"), after.availableBalance());
    assertEquals(new BigDecimal("0.00"), after.heldBalance());
  }

  @Test
  void upgradesVerificationFromBasicToVerifiedAndRejectsRedundantOrMissing() {
    UUID userId = UUID.randomUUID();
    authenticate(userId, "ROLE_CUSTOMER");
    accountsService.registerAccount(userId, AccountRole.CUSTOMER, VerificationLevel.BASIC);

    UUID supportId = UUID.randomUUID();
    authenticate(supportId, "ROLE_SUPPORT");
    accountsService.registerAccount(supportId, AccountRole.SUPPORT, VerificationLevel.VERIFIED);

    AccountProfile upgraded = accountsService.upgradeVerification(userId, "KYC approved");
    assertEquals(VerificationLevel.VERIFIED, upgraded.verificationLevel());
    assertEquals(
        VerificationLevel.VERIFIED, accountsService.getAccount(userId).verificationLevel());
    assertEquals(
        1L,
        jdbcTemplate.queryForObject(
            "select count(*) from audit_logs where actor_id = ? "
                + "and action = 'ACCOUNT_VERIFICATION_UPGRADED'",
            Long.class,
            supportId));

    assertThrows(
        IllegalStateException.class,
        () -> accountsService.upgradeVerification(userId, "Already verified"));

    UUID missingUserId = UUID.randomUUID();
    assertThrows(
        NoSuchElementException.class,
        () -> accountsService.upgradeVerification(missingUserId, "Missing"));
  }

  @Test
  void enforcesSupportOrAdminAuthorizationOnPrivilegedAccountOperations() {
    UUID customerId = UUID.randomUUID();
    authenticate(customerId, "ROLE_CUSTOMER");
    accountsService.registerAccount(customerId, AccountRole.CUSTOMER, VerificationLevel.BASIC);

    UUID agentId = UUID.randomUUID();
    authenticate(agentId, "ROLE_AGENT");
    accountsService.registerAccount(agentId, AccountRole.AGENT, VerificationLevel.BASIC);

    UUID supportId = UUID.randomUUID();
    authenticate(supportId, "ROLE_SUPPORT");
    accountsService.registerAccount(supportId, AccountRole.SUPPORT, VerificationLevel.VERIFIED);

    UUID adminId = UUID.randomUUID();
    authenticate(adminId, "ROLE_ADMIN");
    accountsService.registerAccount(adminId, AccountRole.ADMIN, VerificationLevel.VERIFIED);

    for (String unauthorizedRole : List.of("ROLE_CUSTOMER", "ROLE_AGENT")) {
      UUID callerId = unauthorizedRole.equals("ROLE_CUSTOMER") ? customerId : agentId;
      authenticate(callerId, unauthorizedRole);
      assertThrows(
          AccessDeniedException.class,
          () -> accountsService.deactivateAccount(customerId, "Unauthorized"));
      assertThrows(
          AccessDeniedException.class,
          () -> accountsService.activateAccount(customerId, "Unauthorized"));
      assertThrows(
          AccessDeniedException.class,
          () -> accountsService.upgradeVerification(customerId, "Unauthorized"));
    }

    AccountProfile unchanged = accountsService.getAccount(customerId);
    assertTrue(unchanged.active());
    assertEquals(VerificationLevel.BASIC, unchanged.verificationLevel());
    assertEquals(
        0L,
        jdbcTemplate.queryForObject(
            "select count(*) from audit_logs where entity_id = ? and action in "
                + "('ACCOUNT_ACTIVATED', 'ACCOUNT_DEACTIVATED', 'ACCOUNT_VERIFICATION_UPGRADED')",
            Long.class,
            customerId.toString()));

    authenticate(supportId, "ROLE_SUPPORT");
    assertFalse(accountsService.deactivateAccount(customerId, "Support deactivate").active());
    assertTrue(accountsService.activateAccount(customerId, "Support activate").active());
    assertEquals(
        VerificationLevel.VERIFIED,
        accountsService.upgradeVerification(customerId, "Support verify").verificationLevel());

    UUID secondCustomerId = UUID.randomUUID();
    authenticate(secondCustomerId, "ROLE_CUSTOMER");
    accountsService.registerAccount(
        secondCustomerId, AccountRole.CUSTOMER, VerificationLevel.BASIC);

    authenticate(adminId, "ROLE_ADMIN");
    assertFalse(accountsService.deactivateAccount(secondCustomerId, "Admin deactivate").active());
    assertTrue(accountsService.activateAccount(secondCustomerId, "Admin activate").active());
    assertEquals(
        VerificationLevel.VERIFIED,
        accountsService.upgradeVerification(secondCustomerId, "Admin verify").verificationLevel());
  }

  @Test
  void registersCustomerWithEncodedPasswordZeroWalletAndSystemAudit() {
    String email = "customer-" + UUID.randomUUID() + "@example.com";
    String phone = "+2010" + Math.abs(UUID.randomUUID().getMostSignificantBits() % 100000000L);
    String rawPassword = "MySecretPassword123";

    AccountProfile profile =
        accountsService.registerCustomer("Mando Customer", email, phone, rawPassword);

    assertEquals(AccountRole.CUSTOMER, profile.role());
    assertEquals(VerificationLevel.BASIC, profile.verificationLevel());
    assertTrue(profile.active());

    WalletSnapshot wallet = accountsService.getWallet(profile.id());
    assertEquals(new BigDecimal("0.00"), wallet.availableBalance());
    assertEquals(new BigDecimal("0.00"), wallet.heldBalance());

    String storedHash =
        jdbcTemplate.queryForObject(
            "select password_hash from users where id = ?", String.class, profile.id());
    assertTrue(passwordEncoder.matches(rawPassword, storedHash));

    Long systemAuditCount =
        jdbcTemplate.queryForObject(
            "select count(*) from audit_logs where actor_id = ? "
                + "and action = 'CUSTOMER_REGISTERED' and entity_id = ?",
            Long.class,
            SecurityActorProvider.SYSTEM_ACTOR_ID,
            profile.id().toString());
    assertEquals(1L, systemAuditCount);

    String upperEmail = email.toUpperCase(java.util.Locale.ROOT);
    assertThrows(
        DuplicateAccountException.class,
        () -> accountsService.registerCustomer("Dup Email", upperEmail, "+201099999999", "pass1"));
    String otherEmail = "other-" + UUID.randomUUID() + "@example.com";
    assertThrows(
        DuplicateAccountException.class,
        () -> accountsService.registerCustomer("Dup Phone", otherEmail, phone, "pass1"));
  }

  @Test
  void rejectsInvalidOrBlankCustomerRegistrationInputs() {
    assertThrows(
        IllegalArgumentException.class,
        () -> accountsService.registerCustomer("  ", "a@b.com", "+201000000001", "pass1"));
    assertThrows(
        IllegalArgumentException.class,
        () -> accountsService.registerCustomer("Name", "not-an-email", "+201000000001", "pass1"));
    assertThrows(
        IllegalArgumentException.class,
        () -> accountsService.registerCustomer("Name", "a@b.com", "  ", "pass1"));
    assertThrows(
        IllegalArgumentException.class,
        () -> accountsService.registerCustomer("Name", "a@b.com", "+201000000001", "  "));
  }

  @Test
  void verifiesV8MigrationAndUniquePartialIndexesOnUsers() {
    Long v8SuccessCount =
        jdbcTemplate.queryForObject(
            "select count(*) from flyway_schema_history where version = '8' and success = true",
            Long.class);
    assertEquals(1L, v8SuccessCount);

    Map<String, Object> systemUser =
        jdbcTemplate.queryForMap(
            "select role, verification_level, active, email, phone_number "
                + "from users where id = ?",
            SecurityActorProvider.SYSTEM_ACTOR_ID);
    assertEquals("ADMIN", systemUser.get("role"));
    assertEquals("VERIFIED", systemUser.get("verification_level"));
    assertEquals(true, systemUser.get("active"));

    UUID legacyOne = UUID.randomUUID();
    UUID legacyTwo = UUID.randomUUID();
    authenticate(legacyOne, "ROLE_CUSTOMER");
    accountsService.registerAccount(legacyOne, AccountRole.CUSTOMER, VerificationLevel.BASIC);
    authenticate(legacyTwo, "ROLE_CUSTOMER");
    accountsService.registerAccount(legacyTwo, AccountRole.CUSTOMER, VerificationLevel.BASIC);

    String uniqueEmail = "v8-" + UUID.randomUUID() + "@example.com";
    String uniquePhone =
        "+2011" + Math.abs(UUID.randomUUID().getMostSignificantBits() % 100000000L);
    UUID firstId = UUID.randomUUID();
    UUID secondId = UUID.randomUUID();
    UUID thirdId = UUID.randomUUID();
    jdbcTemplate.update(
        "insert into users (id, role, verification_level, active, manually_blocked, created_at, "
            + "email, phone_number, full_name, password_hash) "
            + "values (?, 'CUSTOMER', 'BASIC', true, false, current_timestamp, ?, ?, 'User 1', 'h')",
        firstId,
        uniqueEmail,
        uniquePhone);

    assertThrows(
        DataAccessException.class,
        () ->
            jdbcTemplate.update(
                "insert into users (id, role, verification_level, active, manually_blocked, "
                    + "created_at, email, phone_number, full_name, password_hash) "
                    + "values (?, 'CUSTOMER', 'BASIC', true, false, current_timestamp, ?, "
                    + "'+201199999998', 'User 2', 'h')",
                secondId,
                uniqueEmail));
    String otherEmail = "other-" + UUID.randomUUID() + "@example.com";
    assertThrows(
        DataAccessException.class,
        () ->
            jdbcTemplate.update(
                "insert into users (id, role, verification_level, active, manually_blocked, "
                    + "created_at, email, phone_number, full_name, password_hash) "
                    + "values (?, 'CUSTOMER', 'BASIC', true, false, current_timestamp, ?, ?, "
                    + "'User 3', 'h')",
                thirdId,
                otherEmail,
                uniquePhone));
  }

  @Test
  void registersCustomerEndToEndViaRestEndpoint() throws Exception {
    String email = "e2e-" + UUID.randomUUID() + "@example.com";
    String phone = "+2012" + Math.abs(UUID.randomUUID().getMostSignificantBits() % 100000000L);
    String rawPassword = "StrongPassword123";

    mockMvc
        .perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "fullName": "E2E Customer",
                      "email": "%s",
                      "phoneNumber": "%s",
                      "password": "%s"
                    }
                    """
                        .formatted(email, phone, rawPassword)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").isNotEmpty())
        .andExpect(jsonPath("$.fullName").value("E2E Customer"))
        .andExpect(jsonPath("$.email").value(email))
        .andExpect(jsonPath("$.phoneNumber").value(phone))
        .andExpect(jsonPath("$.role").value("CUSTOMER"))
        .andExpect(jsonPath("$.verificationLevel").value("BASIC"))
        .andExpect(jsonPath("$.password").doesNotExist())
        .andExpect(jsonPath("$.passwordHash").doesNotExist());

    Map<String, Object> userRow =
        jdbcTemplate.queryForMap(
            "select id, role, verification_level, active, full_name, email, phone_number, "
                + "password_hash from users where email = ?",
            email);
    UUID userId = (UUID) userRow.get("id");
    assertEquals("CUSTOMER", userRow.get("role"));
    assertEquals("BASIC", userRow.get("verification_level"));
    assertEquals(true, userRow.get("active"));
    assertEquals("E2E Customer", userRow.get("full_name"));
    assertEquals(email, userRow.get("email"));
    assertEquals(phone, userRow.get("phone_number"));
    String storedHash = (String) userRow.get("password_hash");
    assertNotEquals(rawPassword, storedHash);
    assertTrue(passwordEncoder.matches(rawPassword, storedHash));

    Map<String, Object> walletRow =
        jdbcTemplate.queryForMap(
            "select currency, available_balance, held_balance from wallets where user_id = ?",
            userId);
    assertEquals("EGP", walletRow.get("currency"));
    assertEquals(
        0, new BigDecimal("0.00").compareTo((BigDecimal) walletRow.get("available_balance")));
    assertEquals(0, new BigDecimal("0.00").compareTo((BigDecimal) walletRow.get("held_balance")));

    Long auditCount =
        jdbcTemplate.queryForObject(
            "select count(*) from audit_logs where actor_id = ? and action = 'CUSTOMER_REGISTERED' "
                + "and entity_type = 'USER' and entity_id = ?",
            Long.class,
            SecurityActorProvider.SYSTEM_ACTOR_ID,
            userId.toString());
    assertEquals(1L, auditCount);

    long usersBeforeFailures = countAll("users");
    long walletsBeforeFailures = countAll("wallets");
    long auditsBeforeFailures = countAll("audit_logs");

    mockMvc
        .perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "fullName": "Dup Email",
                      "email": "%s",
                      "phoneNumber": "+201299999991",
                      "password": "Password123"
                    }
                    """
                        .formatted(email.toUpperCase(java.util.Locale.ROOT))))
        .andExpect(status().isConflict());

    mockMvc
        .perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "fullName": "Dup Phone",
                      "email": "other-%s@example.com",
                      "phoneNumber": "%s",
                      "password": "Password123"
                    }
                    """
                        .formatted(UUID.randomUUID(), phone)))
        .andExpect(status().isConflict());

    mockMvc
        .perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "fullName": " ",
                      "email": "bad-email",
                      "phoneNumber": "",
                      "password": ""
                    }
                    """))
        .andExpect(status().isBadRequest());

    for (String oversizedPayload :
        List.of(
            """
            {
              "fullName": "%s",
              "email": "oversized-name@example.com",
              "phoneNumber": "+201200000001",
              "password": "Password123"
            }
            """
                .formatted("n".repeat(256)),
            """
            {
              "fullName": "Oversized Email",
              "email": "%s",
              "phoneNumber": "+201200000002",
              "password": "Password123"
            }
            """
                .formatted("e".repeat(245) + "@example.com"),
            """
            {
              "fullName": "Oversized Phone",
              "email": "oversized-phone@example.com",
              "phoneNumber": "%s",
              "password": "Password123"
            }
            """
                .formatted("1".repeat(33)))) {
      long usersBefore = countAll("users");
      long walletsBefore = countAll("wallets");
      long auditsBefore = countAll("audit_logs");

      mockMvc
          .perform(
              post("/api/v1/auth/register")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(oversizedPayload))
          .andExpect(status().isBadRequest());

      assertEquals(usersBefore, countAll("users"));
      assertEquals(walletsBefore, countAll("wallets"));
      assertEquals(auditsBefore, countAll("audit_logs"));
    }

    assertEquals(usersBeforeFailures, countAll("users"));
    assertEquals(walletsBeforeFailures, countAll("wallets"));
    assertEquals(auditsBeforeFailures, countAll("audit_logs"));
  }

  private long countAll(String table) {
    Long result = jdbcTemplate.queryForObject("select count(*) from " + table, Long.class);
    return result == null ? 0L : result;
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
