package tech.eyadsharkawy.ledgerlock.fraud;

import java.util.Objects;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Rejects a new payment after the configured number of recent distinct attempts. */
@Component
@Order(2)
public final class VelocityAbuseRule implements FraudRule {

  private final FraudPolicyProvider policyProvider;

  /** Creates a velocity rule using validated application policy. */
  public VelocityAbuseRule(FraudProperties properties) {
    Objects.requireNonNull(properties, "properties must not be null");
    this.policyProvider = () -> properties;
  }

  /** Creates a velocity rule using the runtime fraud policy provider. */
  @Autowired
  public VelocityAbuseRule(FraudPolicyProvider policyProvider) {
    this.policyProvider = Objects.requireNonNull(policyProvider, "policyProvider must not be null");
  }

  @Override
  public Optional<FraudRejection> evaluate(PaymentRiskContext context) {
    FraudProperties properties = policyProvider.currentPolicy();
    if (context.recentAttempts() >= properties.maxAttempts()) {
      return Optional.of(
          new FraudRejection(
              FraudRejectionCode.VELOCITY_LIMIT_EXCEEDED,
              "Too many payment attempts; account will be blocked temporarily"));
    }
    return Optional.empty();
  }
}
