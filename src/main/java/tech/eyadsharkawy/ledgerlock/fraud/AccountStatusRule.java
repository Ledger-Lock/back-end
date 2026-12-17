package tech.eyadsharkawy.ledgerlock.fraud;

import java.util.Optional;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Rejects inactive or manually/temporarily blocked accounts before payment execution. */
@Component
@Order(1)
public final class AccountStatusRule implements FraudRule {

  @Override
  public Optional<FraudRejection> evaluate(PaymentRiskContext context) {
    if (!context.active()) {
      return rejection(FraudRejectionCode.ACCOUNT_INACTIVE, "Account is inactive");
    }
    if (context.manuallyBlocked()) {
      return rejection(
          FraudRejectionCode.ACCOUNT_MANUALLY_BLOCKED, "Account is blocked by support");
    }
    if (context.velocityBlockedUntil() != null
        && context.velocityBlockedUntil().isAfter(context.now())) {
      return rejection(
          FraudRejectionCode.ACCOUNT_TEMPORARILY_BLOCKED,
          "Account is temporarily blocked until " + context.velocityBlockedUntil());
    }
    return Optional.empty();
  }

  private static Optional<FraudRejection> rejection(FraudRejectionCode code, String message) {
    return Optional.of(new FraudRejection(code, message));
  }
}
