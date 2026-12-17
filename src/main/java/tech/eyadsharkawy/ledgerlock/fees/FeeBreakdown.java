package tech.eyadsharkawy.ledgerlock.fees;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Immutable EGP fee quote for a bill inquiry or payment. */
public record FeeBreakdown(
    BigDecimal billAmount,
    BigDecimal serviceFee,
    BigDecimal agentCommission,
    boolean promotionApplied) {

  private static final int MONEY_SCALE = 2;
  private static final int MONEY_PRECISION = 19;

  /** Validates and normalizes monetary values to EGP precision. */
  public FeeBreakdown {
    billAmount = normalize(billAmount, "billAmount");
    serviceFee = normalize(serviceFee, "serviceFee");
    agentCommission = normalize(agentCommission, "agentCommission");
    if (billAmount.signum() <= 0) {
      throw new IllegalArgumentException("billAmount must be positive");
    }
    requireNumericPrecision(
        billAmount.add(serviceFee).setScale(MONEY_SCALE, RoundingMode.HALF_UP), "totalAmount");
  }

  /** Returns the amount to collect from the customer, including the service fee. */
  public BigDecimal totalAmount() {
    BigDecimal total = billAmount.add(serviceFee).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    requireNumericPrecision(total, "totalAmount");
    return total;
  }

  private static BigDecimal normalize(BigDecimal amount, String name) {
    Objects.requireNonNull(amount, name + " must not be null");
    if (amount.compareTo(BigDecimal.ZERO) < 0) {
      throw new IllegalArgumentException(name + " must not be negative");
    }
    BigDecimal normalized = amount.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    requireNumericPrecision(normalized, name);
    return normalized;
  }

  private static void requireNumericPrecision(BigDecimal value, String name) {
    if (value.precision() > MONEY_PRECISION) {
      throw new IllegalArgumentException(name + " must fit NUMERIC(19,2)");
    }
  }
}
