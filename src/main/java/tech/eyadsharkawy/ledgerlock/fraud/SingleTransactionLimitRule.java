package tech.eyadsharkawy.ledgerlock.fraud;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Applies the stricter of global and service-specific principal bounds before funds are held. */
@Component
@Order(3)
public final class SingleTransactionLimitRule implements FraudRule {

  private final FraudPolicyProvider policyProvider;

  /** Creates the single-payment rule using validated application policy. */
  public SingleTransactionLimitRule(FraudProperties properties) {
    Objects.requireNonNull(properties, "properties must not be null");
    this.policyProvider = () -> properties;
  }

  /** Creates the single-payment rule using the runtime fraud policy provider. */
  @Autowired
  public SingleTransactionLimitRule(FraudPolicyProvider policyProvider) {
    this.policyProvider = Objects.requireNonNull(policyProvider, "policyProvider must not be null");
  }

  @Override
  public Optional<FraudRejection> evaluate(PaymentRiskContext context) {
    FraudProperties properties = policyProvider.currentPolicy();
    BigDecimal effectiveMin = properties.singlePaymentMinimum();
    BigDecimal effectiveMax = properties.singlePaymentMaximum();
    if (context.serviceBounds() != null) {
      effectiveMin = effectiveMin.max(context.serviceBounds().minimum());
      effectiveMax = effectiveMax.min(context.serviceBounds().maximum());
    }
    if (context.billAmount().compareTo(effectiveMin) < 0
        || context.billAmount().compareTo(effectiveMax) > 0) {
      return Optional.of(
          new FraudRejection(
              FraudRejectionCode.SINGLE_LIMIT_EXCEEDED,
              "Payment amount is outside the permitted single-payment range"));
    }
    return Optional.empty();
  }
}
