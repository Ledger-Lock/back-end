package tech.eyadsharkawy.ledgerlock.payment;

import java.util.Objects;
import java.util.Optional;
import tech.eyadsharkawy.ledgerlock.fraud.FraudRejection;
import tech.eyadsharkawy.ledgerlock.payment.domain.Payment;

/** Result of a payment initiation or idempotent financial callback. */
public record PaymentExecutionResult(
    Payment payment, boolean duplicate, Optional<FraudRejection> rejection) {

  /** Validates the returned payment and rejection container. */
  public PaymentExecutionResult {
    Objects.requireNonNull(payment, "payment must not be null");
    Objects.requireNonNull(rejection, "rejection must not be null");
  }
}
