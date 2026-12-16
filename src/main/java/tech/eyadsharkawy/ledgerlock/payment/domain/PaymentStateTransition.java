package tech.eyadsharkawy.ledgerlock.payment.domain;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/** Immutable record of one payment lifecycle transition. */
public record PaymentStateTransition(
    PaymentStatus fromStatus, PaymentStatus toStatus, String reason, Instant transitionedAt) {

  /** Validates transition history invariants and normalizes timestamp precision. */
  public PaymentStateTransition {
    Objects.requireNonNull(fromStatus, "fromStatus must not be null");
    Objects.requireNonNull(toStatus, "toStatus must not be null");
    Objects.requireNonNull(reason, "reason must not be null");
    Objects.requireNonNull(transitionedAt, "transitionedAt must not be null");
    transitionedAt = transitionedAt.truncatedTo(ChronoUnit.MICROS);
    if (reason.isBlank() || reason.length() > 500) {
      throw new IllegalArgumentException("reason must contain between 1 and 500 characters");
    }
    if (!fromStatus.canTransitionTo(toStatus)) {
      throw new IllegalArgumentException("Transition history contains an invalid state change");
    }
  }
}
