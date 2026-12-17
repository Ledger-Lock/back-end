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

  private static final int MONEY_PRECISION = 19;
  private static final int PAYMENT_REFERENCE_MAX_LENGTH = 64;
  private static final int ACCOUNT_CODE_MAX_LENGTH = 96;
  private static final int REASON_MAX_LENGTH = 500;

  /** Validates the immutable movement snapshot. */
  public LedgerEntry {
    Objects.requireNonNull(id, "id must not be null");
    Objects.requireNonNull(type, "type must not be null");
    Objects.requireNonNull(amount, "amount must not be null");
    Objects.requireNonNull(paymentReference, "paymentReference must not be null");
    Objects.requireNonNull(reason, "reason must not be null");
    Objects.requireNonNull(createdAt, "createdAt must not be null");
    amount = amount.setScale(2, RoundingMode.HALF_UP);
    if ((walletId == null) == (accountCode == null) || amount.signum() <= 0) {
      throw new IllegalArgumentException(
          "A ledger entry must identify one account and a positive amount");
    }
    if (walletId != null && !isWalletMovement(type)) {
      throw new IllegalArgumentException("Ledger type is not valid for a wallet movement: " + type);
    }
    if (accountCode != null && !isSystemMovement(type)) {
      throw new IllegalArgumentException("Ledger type is not valid for a system account: " + type);
    }
    requireText(paymentReference, "paymentReference", PAYMENT_REFERENCE_MAX_LENGTH);
    requireText(reason, "reason", REASON_MAX_LENGTH);
    requireNumericPrecision(amount, "amount");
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
      requireText(accountCode, "accountCode", ACCOUNT_CODE_MAX_LENGTH);
    } else {
      availableAfter = availableAfter.setScale(2, RoundingMode.HALF_UP);
      heldAfter = heldAfter.setScale(2, RoundingMode.HALF_UP);
      requireNumericPrecision(availableAfter, "availableAfter");
      requireNumericPrecision(heldAfter, "heldAfter");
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
    requireText(accountCode, "accountCode", ACCOUNT_CODE_MAX_LENGTH);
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

  private static void requireText(String value, String name, int maxLength) {
    if (value == null || value.isBlank() || value.length() > maxLength) {
      throw new IllegalArgumentException(
          name + " must contain between 1 and " + maxLength + " characters");
    }
  }

  private static void requireNumericPrecision(BigDecimal value, String name) {
    if (value.precision() > MONEY_PRECISION) {
      throw new IllegalArgumentException(name + " must fit NUMERIC(19,2)");
    }
  }

  private static boolean isWalletMovement(LedgerEntryType type) {
    return switch (type) {
      case TOP_UP, HOLD, RELEASE, CAPTURE, AGENT_COMMISSION, COMMISSION_REVERSAL, REFUND -> true;
      case FEE_REVENUE, COMMISSION_RECOVERY -> false;
    };
  }

  private static boolean isSystemMovement(LedgerEntryType type) {
    return switch (type) {
      case FEE_REVENUE, AGENT_COMMISSION, COMMISSION_REVERSAL, COMMISSION_RECOVERY, REFUND -> true;
      case TOP_UP, HOLD, RELEASE, CAPTURE -> false;
    };
  }
}
