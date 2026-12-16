package tech.eyadsharkawy.ledgerlock.payment.domain;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Immutable re-query retry counter and next scheduled attempt timestamp for a payment. */
public record PaymentRetryState(int retryCount, Instant nextRetryAt) {

  /** Validates retry invariants and normalizes timestamp precision to microseconds. */
  public PaymentRetryState {
    if (retryCount < 0) {
      throw new IllegalArgumentException("retryCount must not be negative");
    }
    nextRetryAt = nextRetryAt == null ? null : nextRetryAt.truncatedTo(ChronoUnit.MICROS);
  }

  /** Returns the initial retry state before any {@code UNKNOWN} re-query attempts. */
  public static PaymentRetryState initial() {
    return new PaymentRetryState(0, null);
  }
}
