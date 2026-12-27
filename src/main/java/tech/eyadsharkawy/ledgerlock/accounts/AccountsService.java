package tech.eyadsharkawy.ledgerlock.accounts;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import tech.eyadsharkawy.ledgerlock.accounts.domain.LedgerEntry;
import tech.eyadsharkawy.ledgerlock.accounts.domain.LedgerEntryType;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;

/** Public accounts-module operations used by payment, fraud, and support workflows. */
public interface AccountsService {

  /** Registers an account with a zero-balance EGP wallet and immutable audit record. */
  AccountProfile registerAccount(UUID id, AccountRole role, VerificationLevel verificationLevel);

  /** Self-registers a BASIC CUSTOMER account with a zero-balance EGP wallet and system audit. */
  AccountProfile registerCustomer(
      String fullName, String email, String phoneNumber, String rawPassword);

  /**
   * Provisions a VERIFIED AGENT, SUPPORT, or ADMIN account with credentials, a zero-balance wallet,
   * and an immutable audit log entry.
   */
  AccountDetails provisionAccount(
      String fullName,
      String email,
      String phoneNumber,
      String rawPassword,
      AccountRole role,
      String reason);

  /**
   * Bootstraps a default VERIFIED ADMIN account on startup if no credentialed ADMIN exists yet.
   * Returns empty when a credentialed ADMIN is already present.
   */
  Optional<AccountProfile> bootstrapAdmin(
      String fullName, String email, String phoneNumber, String rawPassword);

  /** Authenticates an active account by case-insensitive email and raw password. */
  AccountProfile authenticate(String email, String rawPassword);

  /** Returns account data needed for authorization and fraud evaluation. */
  AccountProfile getAccount(UUID userId);

  /** Returns full non-sensitive account details including profile contact fields. */
  AccountDetails getAccountDetails(UUID userId);

  /** Searches non-sensitive account profiles by optional query string and role. */
  Page<AccountDetails> searchAccounts(String query, AccountRole role, Pageable pageable);

  /** Returns up to 200 account UUIDs matching name, email, phone number, or ID substring. */
  default List<UUID> findAccountIdsMatching(String query) {
    return List.of();
  }

  /** Locks and returns the account row for serialized risk evaluation or commission updates. */
  AccountProfile lockAccount(UUID userId);

  /** Returns a read-only wallet balance snapshot for the specified owner. */
  WalletSnapshot getWallet(UUID userId);

  /** Returns the chronological ledger entry history for the specified owner's wallet. */
  List<LedgerEntry> getLedgerHistory(UUID userId);

  /** Returns a paginated, optionally filtered ledger history for the specified owner's wallet. */
  default Page<LedgerEntry> getLedgerHistory(UUID userId, LedgerEntryType type, Pageable pageable) {
    return getLedgerHistory(userId, type, null, pageable);
  }

  /** Returns a paginated, optionally filtered and searched ledger history for a wallet. */
  Page<LedgerEntry> getLedgerHistory(
      UUID userId, LedgerEntryType type, String query, Pageable pageable);

  /** Appends a top-up movement to the wallet and records its audit entry. */
  LedgerEntry creditTopUp(UUID userId, BigDecimal amount, String reference, String reason);

  /** Executes an idempotent wallet top-up for a customer or via an agent cash deposit. */
  LedgerEntry topUp(
      UUID targetUserId, BigDecimal amount, TopUpMethod method, String idempotencyKey);

  /** Credits a customer wallet through a compensating refund movement. */
  LedgerEntry creditRefund(UUID userId, BigDecimal amount, String reference, String reason);

  /** Moves available funds into held funds and appends an immutable hold movement. */
  LedgerEntry placeHold(UUID userId, BigDecimal amount, String reference, String reason);

  /** Attempts to place a hold without creating a partial movement when funds are insufficient. */
  boolean tryPlaceHold(UUID userId, BigDecimal amount, String reference, String reason);

  /** Releases a payment hold exactly once and appends an immutable release movement. */
  LedgerEntry releaseHold(UUID userId, BigDecimal amount, String reference, String reason);

  /** Captures held funds after a successful biller response. */
  LedgerEntry captureHold(UUID userId, BigDecimal amount, String reference, String reason);

  /** Records gross platform fee revenue after a payment completes. */
  LedgerEntry recordFeeRevenue(BigDecimal amount, String reference, String reason);

  /** Reverses previously recorded fee revenue for an approved post-completion refund. */
  LedgerEntry reverseFeeRevenue(BigDecimal amount, String reference, String reason);

  /** Credits an agent's wallet after a payment completes, offsetting any commission recovery. */
  BigDecimal creditAgentCommission(
      UUID agentId, BigDecimal amount, String reference, String reason);

  /** Reverses as much paid commission as the agent's available wallet balance can cover. */
  BigDecimal reverseAgentCommission(
      UUID agentId, BigDecimal amount, String reference, String reason);

  /** Sets or clears a support-controlled manual block and writes an audit record. */
  AccountProfile setManualBlock(UUID userId, boolean blocked, String reason);

  /** Stores a temporary velocity block that expires at the supplied instant. */
  AccountProfile blockForVelocity(UUID userId, Instant blockedUntil, String reason);

  /** Activates an account and writes an immutable audit record. */
  AccountProfile activateAccount(UUID userId, String reason);

  /** Deactivates an account and writes an immutable audit record. */
  AccountProfile deactivateAccount(UUID userId, String reason);

  /** Upgrades an account from BASIC to VERIFIED and writes an immutable audit record. */
  AccountProfile upgradeVerification(UUID userId, String reason);

  /** Returns immutable ledger movements recorded for a payment reference in chronological order. */
  List<LedgerEntry> getEntriesForPaymentReference(String paymentReference);
}
