package tech.eyadsharkawy.ledgerlock.fraud;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.ZoneId;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Validated limits and velocity policy used by payment fraud checks. */
@ConfigurationProperties(prefix = "ledgerlock.fraud")
public record FraudProperties(
    BigDecimal singlePaymentMinimum,
    BigDecimal singlePaymentMaximum,
    BigDecimal basicDailyLimit,
    BigDecimal verifiedDailyLimit,
    int maxAttempts,
    Duration velocityWindow,
    Duration velocityBlockDuration,
    ZoneId accountingZone) {

  /** Rejects invalid policy values during application startup. */
  public FraudProperties {
    requirePositive(singlePaymentMinimum, "singlePaymentMinimum");
    requirePositive(singlePaymentMaximum, "singlePaymentMaximum");
    requirePositive(basicDailyLimit, "basicDailyLimit");
    requirePositive(verifiedDailyLimit, "verifiedDailyLimit");
    Objects.requireNonNull(velocityWindow, "velocityWindow must not be null");
    Objects.requireNonNull(velocityBlockDuration, "velocityBlockDuration must not be null");
    Objects.requireNonNull(accountingZone, "accountingZone must not be null");
    if (singlePaymentMinimum.compareTo(singlePaymentMaximum) > 0
        || maxAttempts <= 0
        || velocityWindow.isNegative()
        || velocityWindow.isZero()
        || velocityBlockDuration.isNegative()
        || velocityBlockDuration.isZero()) {
      throw new IllegalArgumentException("Fraud limits and velocity settings are inconsistent");
    }
  }

  private static void requirePositive(BigDecimal value, String property) {
    Objects.requireNonNull(value, property + " must not be null");
    if (value.signum() <= 0) {
      throw new IllegalArgumentException(property + " must be positive");
    }
  }
}
