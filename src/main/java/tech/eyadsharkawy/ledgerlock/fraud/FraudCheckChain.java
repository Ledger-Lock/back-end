package tech.eyadsharkawy.ledgerlock.fraud;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Runs ordered fraud rules and stops at the first rejection. */
public final class FraudCheckChain {

  private final List<FraudRule> rules;

  /** Creates a rule chain in the exact order in which checks must run. */
  public FraudCheckChain(List<FraudRule> rules) {
    Objects.requireNonNull(rules, "rules must not be null");
    if (rules.isEmpty() || rules.stream().anyMatch(Objects::isNull)) {
      throw new IllegalArgumentException("rules must contain at least one non-null rule");
    }
    this.rules = List.copyOf(rules);
  }

  /** Returns the first rule rejection, or empty when the payment passes all checks. */
  public Optional<FraudRejection> evaluate(PaymentRiskContext context) {
    Objects.requireNonNull(context, "context must not be null");
    for (FraudRule rule : rules) {
      Optional<FraudRejection> rejection = rule.evaluate(context);
      if (rejection.isPresent()) {
        return rejection;
      }
    }
    return Optional.empty();
  }
}
