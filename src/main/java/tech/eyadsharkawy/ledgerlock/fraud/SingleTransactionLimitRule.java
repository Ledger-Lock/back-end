package tech.eyadsharkawy.ledgerlock.fraud;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Applies the stricter of global and service-specific principal bounds before funds are held. */
@Component
@Order(3)
public final class SingleTransactionLimitRule implements FraudRule {

  private final FraudProperties properties;

  /** Creates the single-payment rule using validated application policy. */
  public SingleTransactionLimitRule(FraudProperties properties) {
    this.properties = Objects.requireNonNull(properties, "properties must not be null");
  }

  @Override
  public Optional<FraudRejection> evaluate(PaymentRiskContext context) {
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
