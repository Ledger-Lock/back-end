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
    this.availableBalance = nonNegativeBalance(availableBalance, "availableBalance");
    this.heldBalance = nonNegativeBalance(heldBalance, "heldBalance");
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
    BigDecimal value = positiveAmount(amount);
    availableBalance = availableBalance.add(value);
    return append(type, value, paymentReference, reason, at);
  }

  /** Moves available funds to held funds before a biller request is sent. */
  public LedgerEntry hold(BigDecimal amount, String paymentReference, String reason, Instant at) {
    BigDecimal value = positiveAmount(amount);
    requireAtLeast(availableBalance, value, "Available balance is insufficient");
    availableBalance = availableBalance.subtract(value);
    heldBalance = heldBalance.add(value);
    return append(LedgerEntryType.HOLD, value, paymentReference, reason, at);
  }

  /** Releases a failed payment hold back to available funds. */
  public LedgerEntry release(
      BigDecimal amount, String paymentReference, String reason, Instant at) {
    BigDecimal value = positiveAmount(amount);
    requireAtLeast(heldBalance, value, "Held balance is insufficient");
    heldBalance = heldBalance.subtract(value);
    availableBalance = availableBalance.add(value);
    return append(LedgerEntryType.RELEASE, value, paymentReference, reason, at);
  }

  /** Captures held funds after a successful biller response. */
  public LedgerEntry capture(
      BigDecimal amount, String paymentReference, String reason, Instant at) {
    BigDecimal value = positiveAmount(amount);
    requireAtLeast(heldBalance, value, "Held balance is insufficient");
    heldBalance = heldBalance.subtract(value);
    return append(LedgerEntryType.CAPTURE, value, paymentReference, reason, at);
  }

  /** Recovers available commission funds without allowing the agent wallet to become negative. */
  public BigDecimal reverseCommission(
      BigDecimal amount, String paymentReference, String reason, Instant at) {
    BigDecimal requested = positiveAmount(amount);
    BigDecimal recovered = availableBalance.min(requested);
    if (recovered.signum() > 0) {
      availableBalance = availableBalance.subtract(recovered);
      append(LedgerEntryType.COMMISSION_REVERSAL, recovered, paymentReference, reason, at);
    }
    return recovered;
  }

  private LedgerEntry append(
      LedgerEntryType type, BigDecimal amount, String paymentReference, String reason, Instant at) {
    if (paymentReference == null || paymentReference.isBlank()) {
      throw new IllegalArgumentException("paymentReference must not be blank");
    }
    if (reason == null || reason.isBlank()) {
      throw new IllegalArgumentException("reason must not be blank");
    }
    Objects.requireNonNull(at, "at must not be null");
    LedgerEntry entry =
        new LedgerEntry(
            UUID.randomUUID(),
            id,
            null,
            type,
            amount,
            paymentReference,
            reason,
            availableBalance,
            heldBalance,
            at);
    entries.add(entry);
    return entry;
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
    return value;
  }

  private static void requireAtLeast(BigDecimal balance, BigDecimal amount, String message) {
    if (balance.compareTo(amount) < 0) {
      throw new InsufficientFundsException(message);
    }
  }
}
