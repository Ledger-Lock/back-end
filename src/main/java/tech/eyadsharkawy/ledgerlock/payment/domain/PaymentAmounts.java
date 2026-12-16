package tech.eyadsharkawy.ledgerlock.payment.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Immutable monetary breakdown for a bill payment, normalized to EGP scale 2. */
public record PaymentAmounts(
    BigDecimal billAmount, BigDecimal serviceFee, BigDecimal agentCommission) {

  private static final int MONEY_SCALE = 2;

  /** Validates and normalizes all payment monetary amounts. */
  public PaymentAmounts {
    billAmount = normalizeAmount(billAmount, "billAmount");
    serviceFee = normalizeAmount(serviceFee, "serviceFee");
    agentCommission = normalizeAmount(agentCommission, "agentCommission");
  }

  /** Returns the total amount held from the payer wallet ({@code billAmount + serviceFee}). */
  public BigDecimal totalAmount() {
    return billAmount.add(serviceFee).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
  }

  private static BigDecimal normalizeAmount(BigDecimal value, String fieldName) {
    Objects.requireNonNull(value, fieldName + " must not be null");
    if (value.compareTo(BigDecimal.ZERO) < 0) {
      throw new IllegalArgumentException(fieldName + " must not be negative");
    }
    return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
  }
}
