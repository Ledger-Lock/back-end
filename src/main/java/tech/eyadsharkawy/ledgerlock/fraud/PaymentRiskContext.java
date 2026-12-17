package tech.eyadsharkawy.ledgerlock.fraud;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;

/** Immutable facts required to evaluate account, velocity, and payment-limit rules. */
public record PaymentRiskContext(
    UUID payerUserId,
    BigDecimal billAmount,
    BigDecimal dailyPrincipalAmount,
    int recentAttempts,
    VerificationLevel verificationLevel,
    boolean active,
    boolean manuallyBlocked,
    Instant velocityBlockedUntil,
    Instant now,
    ServiceAmountBounds serviceBounds) {

  /** Validates payment facts before running the fraud rule chain. */
  public PaymentRiskContext {
    Objects.requireNonNull(payerUserId, "payerUserId must not be null");
    Objects.requireNonNull(billAmount, "billAmount must not be null");
    Objects.requireNonNull(dailyPrincipalAmount, "dailyPrincipalAmount must not be null");
    Objects.requireNonNull(verificationLevel, "verificationLevel must not be null");
    Objects.requireNonNull(now, "now must not be null");
    if (billAmount.signum() <= 0 || dailyPrincipalAmount.signum() < 0 || recentAttempts < 0) {
      throw new IllegalArgumentException("Risk amounts and attempt counts are invalid");
    }
  }
}
