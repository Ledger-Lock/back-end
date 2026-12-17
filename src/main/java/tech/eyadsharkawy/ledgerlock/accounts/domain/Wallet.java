package tech.eyadsharkawy.ledgerlock.accounts.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Wallet aggregate that changes balances only when appending an immutable ledger movement. */
public final class Wallet {

  private static final int MONEY_SCALE = 2;
  private static final int MONEY_PRECISION = 19;
  private static final int PAYMENT_REFERENCE_MAX_LENGTH = 64;
  private static final int REASON_MAX_LENGTH = 500;
  private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(MONEY_SCALE);

  private final UUID id;
  private final List<LedgerEntry> entries = new ArrayList<>();
  private BigDecimal availableBalance = ZERO;
  private BigDecimal heldBalance = ZERO;

  /** Creates a zero-balance wallet; funds must enter through a ledger movement. */
  public Wallet(UUID id) {
    this.id = Objects.requireNonNull(id, "id must not be null");
  }

  private Wallet(UUID id, BigDecimal availableBalance, BigDecimal heldBalance) {
    this(id);
    setBalances(availableBalance, heldBalance);
  }

  /** Restores a persisted balance snapshot before applying a new ledger movement. */
  public static Wallet restore(UUID id, BigDecimal availableBalance, BigDecimal heldBalance) {
    return new Wallet(id, availableBalance, heldBalance);
  }

  /** Returns the wallet identifier. */
  public UUID id() {
    return id;
  }

  /** Returns the available balance. */
  public BigDecimal availableBalance() {
    return availableBalance;
  }

  /** Returns the held balance. */
  public BigDecimal heldBalance() {
    return heldBalance;
  }

  /** Returns an immutable snapshot of the append-only wallet movements. */
  public List<LedgerEntry> entries() {
    return List.copyOf(entries);
  }

  /** Credits a top-up, refund, or completed agent commission to available funds. */
  public LedgerEntry credit(
      LedgerEntryType type, BigDecimal amount, String paymentReference, String reason, Instant at) {
    if (type != LedgerEntryType.TOP_UP
        && type != LedgerEntryType.REFUND
        && type != LedgerEntryType.AGENT_COMMISSION) {
      throw new IllegalArgumentException("Unsupported wallet credit type: " + type);
    }
    validateMovementMetadata(paymentReference, reason, at);
    BigDecimal value = positiveAmount(amount);
    return append(
        type, value, paymentReference, reason, availableBalance.add(value), heldBalance, at);
  }

  /** Moves available funds to held funds before a biller request is sent. */
  public LedgerEntry hold(BigDecimal amount, String paymentReference, String reason, Instant at) {
    validateMovementMetadata(paymentReference, reason, at);
    BigDecimal value = positiveAmount(amount);
    requireAtLeast(availableBalance, value, "Available balance is insufficient");
    return append(
        LedgerEntryType.HOLD,
        value,
        paymentReference,
        reason,
        availableBalance.subtract(value),
        heldBalance.add(value),
        at);
  }

  /** Releases a failed payment hold back to available funds. */
  public LedgerEntry release(
      BigDecimal amount, String paymentReference, String reason, Instant at) {
    validateMovementMetadata(paymentReference, reason, at);
    BigDecimal value = positiveAmount(amount);
    requireAtLeast(heldBalance, value, "Held balance is insufficient");
    return append(
        LedgerEntryType.RELEASE,
        value,
        paymentReference,
        reason,
        availableBalance.add(value),
        heldBalance.subtract(value),
        at);
  }

  /** Captures held funds after a successful biller response. */
  public LedgerEntry capture(
      BigDecimal amount, String paymentReference, String reason, Instant at) {
    validateMovementMetadata(paymentReference, reason, at);
    BigDecimal value = positiveAmount(amount);
    requireAtLeast(heldBalance, value, "Held balance is insufficient");
    return append(
        LedgerEntryType.CAPTURE,
        value,
        paymentReference,
        reason,
        availableBalance,
        heldBalance.subtract(value),
        at);
  }

  /** Recovers available commission funds without allowing the agent wallet to become negative. */
  public BigDecimal reverseCommission(
      BigDecimal amount, String paymentReference, String reason, Instant at) {
    validateMovementMetadata(paymentReference, reason, at);
    BigDecimal requested = positiveAmount(amount);
    BigDecimal recovered = availableBalance.min(requested);
    if (recovered.signum() > 0) {
      append(
          LedgerEntryType.COMMISSION_REVERSAL,
          recovered,
          paymentReference,
          reason,
          availableBalance.subtract(recovered),
          heldBalance,
          at);
    }
    return recovered;
  }

  private LedgerEntry append(
      LedgerEntryType type,
      BigDecimal amount,
      String paymentReference,
      String reason,
      BigDecimal availableAfter,
      BigDecimal heldAfter,
      Instant at) {
    BigDecimal normalizedAvailable = nonNegativeBalance(availableAfter, "availableAfter");
    BigDecimal normalizedHeld = nonNegativeBalance(heldAfter, "heldAfter");
    LedgerEntry entry =
        new LedgerEntry(
            UUID.randomUUID(),
            id,
            null,
            type,
            amount,
            paymentReference,
            reason,
            normalizedAvailable,
            normalizedHeld,
            at);
    availableBalance = normalizedAvailable;
    heldBalance = normalizedHeld;
    entries.add(entry);
    return entry;
  }

  private void setBalances(BigDecimal available, BigDecimal held) {
    BigDecimal normalizedAvailable = nonNegativeBalance(available, "availableBalance");
    BigDecimal normalizedHeld = nonNegativeBalance(held, "heldBalance");
    availableBalance = normalizedAvailable;
    heldBalance = normalizedHeld;
  }

  private static BigDecimal positiveAmount(BigDecimal amount) {
    Objects.requireNonNull(amount, "amount must not be null");
    if (amount.stripTrailingZeros().scale() > MONEY_SCALE) {
      throw new IllegalArgumentException("amount must not have more than 2 decimal places");
    }
    BigDecimal value = amount.setScale(MONEY_SCALE, RoundingMode.UNNECESSARY);
    if (value.signum() <= 0) {
      throw new IllegalArgumentException("amount must be positive");
    }
    requireNumericPrecision(value, "amount");
    return value;
  }

  private static BigDecimal nonNegativeBalance(BigDecimal balance, String name) {
    Objects.requireNonNull(balance, name + " must not be null");
    if (balance.stripTrailingZeros().scale() > MONEY_SCALE) {
      throw new IllegalArgumentException(name + " must not have more than 2 decimal places");
    }
    BigDecimal value = balance.setScale(MONEY_SCALE, RoundingMode.UNNECESSARY);
    if (value.signum() < 0) {
      throw new IllegalArgumentException(name + " must not be negative");
    }
    requireNumericPrecision(value, name);
    return value;
  }

  private static void requireNumericPrecision(BigDecimal value, String name) {
    if (value.precision() > MONEY_PRECISION) {
      throw new IllegalArgumentException(name + " must fit NUMERIC(19,2)");
    }
  }

  private static void validateMovementMetadata(String paymentReference, String reason, Instant at) {
    requireText(paymentReference, "paymentReference", PAYMENT_REFERENCE_MAX_LENGTH);
    requireText(reason, "reason", REASON_MAX_LENGTH);
    Objects.requireNonNull(at, "at must not be null");
  }

  private static void requireText(String value, String name, int maxLength) {
    if (value == null || value.isBlank() || value.length() > maxLength) {
      throw new IllegalArgumentException(
          name + " must contain between 1 and " + maxLength + " characters");
    }
  }

  private static void requireAtLeast(BigDecimal balance, BigDecimal amount, String message) {
    if (balance.compareTo(amount) < 0) {
      throw new InsufficientFundsException(message);
    }
  }
}
