package tech.eyadsharkawy.ledgerlock.payment.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Immutable monetary breakdown for a bill payment, normalized to EGP scale 2. */
public record PaymentAmounts(
    BigDecimal billAmount, BigDecimal serviceFee, BigDecimal agentCommission) {

  private static final int MONEY_SCALE = 2;
  private static final int MONEY_PRECISION = 19;

  /** Validates and normalizes all payment monetary amounts. */
  public PaymentAmounts {
    billAmount = normalizeAmount(billAmount, "billAmount");
    serviceFee = normalizeAmount(serviceFee, "serviceFee");
    agentCommission = normalizeAmount(agentCommission, "agentCommission");
    if (billAmount.signum() <= 0) {
      throw new IllegalArgumentException("billAmount must be positive");
    }
    requireNumericPrecision(
        billAmount.add(serviceFee).setScale(MONEY_SCALE, RoundingMode.HALF_UP), "totalAmount");
  }

  /** Returns the total amount held from the payer wallet ({@code billAmount + serviceFee}). */
  public BigDecimal totalAmount() {
    BigDecimal total = billAmount.add(serviceFee).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    requireNumericPrecision(total, "totalAmount");
    return total;
  }

  private static BigDecimal normalizeAmount(BigDecimal value, String fieldName) {
    Objects.requireNonNull(value, fieldName + " must not be null");
    if (value.compareTo(BigDecimal.ZERO) < 0) {
      throw new IllegalArgumentException(fieldName + " must not be negative");
    }
    BigDecimal normalized = value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    requireNumericPrecision(normalized, fieldName);
    return normalized;
  }

  private static void requireNumericPrecision(BigDecimal value, String fieldName) {
    if (value.precision() > MONEY_PRECISION) {
      throw new IllegalArgumentException(fieldName + " must fit NUMERIC(19,2)");
    }
  }
}
