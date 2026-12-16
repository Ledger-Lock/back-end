package tech.eyadsharkawy.ledgerlock.fraud;

import java.util.Optional;

/** One ordered payment risk rule in the fraud chain. */
public interface FraudRule {

  /** Returns a rejection when the supplied risk facts violate this rule. */
  Optional<FraudRejection> evaluate(PaymentRiskContext context);
}
