package tech.eyadsharkawy.ledgerlock.fraud;

import java.math.BigDecimal;
import java.util.Objects;

/** Optional biller-service principal limits combined with the global fraud bounds. */
public record ServiceAmountBounds(BigDecimal minimum, BigDecimal maximum) {

  /** Validates positive, ordered service-level payment bounds. */
  public ServiceAmountBounds {
    Objects.requireNonNull(minimum, "minimum must not be null");
    Objects.requireNonNull(maximum, "maximum must not be null");
    if (minimum.signum() <= 0 || maximum.signum() <= 0 || minimum.compareTo(maximum) > 0) {
      throw new IllegalArgumentException("Service amount bounds must be positive and ordered");
    }
  }
}
