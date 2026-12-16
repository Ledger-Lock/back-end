package tech.eyadsharkawy.ledgerlock.fraud;

import java.util.Objects;

/** Immutable rejection returned by the first matching fraud rule. */
public record FraudRejection(FraudRejectionCode code, String message) {

  /** Validates the rejection code and customer-facing explanation. */
  public FraudRejection {
    Objects.requireNonNull(code, "code must not be null");
    Objects.requireNonNull(message, "message must not be null");
    if (message.isBlank()) {
      throw new IllegalArgumentException("message must not be blank");
    }
  }
}
