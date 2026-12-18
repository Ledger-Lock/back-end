package tech.eyadsharkawy.ledgerlock.fraud;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;

/** Applies the daily principal limit for the customer's verification tier. */
@Component
@Order(4)
public final class DailyPaymentLimitRule implements FraudRule {

  private final FraudPolicyProvider policyProvider;

  /** Creates the daily limit rule using validated application policy. */
  public DailyPaymentLimitRule(FraudProperties properties) {
    Objects.requireNonNull(properties, "properties must not be null");
    this.policyProvider = () -> properties;
  }

  /** Creates the daily limit rule using the runtime fraud policy provider. */
  @Autowired
  public DailyPaymentLimitRule(FraudPolicyProvider policyProvider) {
    this.policyProvider = Objects.requireNonNull(policyProvider, "policyProvider must not be null");
  }

  @Override
  public Optional<FraudRejection> evaluate(PaymentRiskContext context) {
    FraudProperties properties = policyProvider.currentPolicy();
    BigDecimal limit =
        context.verificationLevel() == VerificationLevel.VERIFIED
            ? properties.verifiedDailyLimit()
            : properties.basicDailyLimit();
    if (context.dailyPrincipalAmount().add(context.billAmount()).compareTo(limit) > 0) {
      return Optional.of(
          new FraudRejection(
              FraudRejectionCode.DAILY_LIMIT_EXCEEDED,
              "Payment exceeds the customer's daily limit"));
    }
    return Optional.empty();
  }
}
