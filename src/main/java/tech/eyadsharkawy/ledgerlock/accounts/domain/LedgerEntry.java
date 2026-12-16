package tech.eyadsharkawy.ledgerlock.accounts.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Immutable record of one wallet movement and the resulting cached wallet balances. */
public record LedgerEntry(
    UUID id,
    UUID walletId,
    String accountCode,
    LedgerEntryType type,
    BigDecimal amount,
    String paymentReference,
    String reason,
    BigDecimal availableAfter,
    BigDecimal heldAfter,
    Instant createdAt) {

  /** Validates the immutable movement snapshot. */
  public LedgerEntry {
    Objects.requireNonNull(id, "id must not be null");
    Objects.requireNonNull(type, "type must not be null");
    Objects.requireNonNull(amount, "amount must not be null");
    Objects.requireNonNull(paymentReference, "paymentReference must not be null");
    Objects.requireNonNull(reason, "reason must not be null");
    Objects.requireNonNull(createdAt, "createdAt must not be null");
    if ((walletId == null) == (accountCode == null) || amount.signum() <= 0) {
      throw new IllegalArgumentException(
          "A ledger entry must identify one account and a positive amount");
    }
    amount = amount.setScale(2, RoundingMode.HALF_UP);
    requireText(paymentReference, "paymentReference");
    requireText(reason, "reason");
    if (walletId != null
        && (availableAfter == null
            || heldAfter == null
            || availableAfter.signum() < 0
            || heldAfter.signum() < 0)) {
      throw new IllegalArgumentException(
          "Wallet movement balances must be present and non-negative");
    }
    if (accountCode != null && (availableAfter != null || heldAfter != null)) {
      throw new IllegalArgumentException("System accounting entries cannot store wallet balances");
    }
    if (accountCode != null) {
      requireText(accountCode, "accountCode");
    } else {
      availableAfter = availableAfter.setScale(2, RoundingMode.HALF_UP);
      heldAfter = heldAfter.setScale(2, RoundingMode.HALF_UP);
    }
  }

  /** Creates an immutable financial posting to a named non-wallet accounting account. */
  public static LedgerEntry systemAccount(
      String accountCode,
      LedgerEntryType type,
      BigDecimal amount,
      String paymentReference,
      String reason,
      Instant createdAt) {
    if (accountCode == null || accountCode.isBlank()) {
      throw new IllegalArgumentException("accountCode must not be blank");
    }
    Objects.requireNonNull(amount, "amount must not be null");
    return new LedgerEntry(
        UUID.randomUUID(),
        null,
        accountCode,
        type,
        amount.setScale(2, RoundingMode.HALF_UP),
        paymentReference,
        reason,
        null,
        null,
        createdAt);
  }

  private static void requireText(String value, String name) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
  }
}
