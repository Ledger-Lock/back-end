package tech.eyadsharkawy.ledgerlock.fraud;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;

/** Applies the daily principal limit for the customer's verification tier. */
@Component
@Order(4)
public final class DailyPaymentLimitRule implements FraudRule {

  private final FraudProperties properties;

  /** Creates the daily limit rule using validated application policy. */
  public DailyPaymentLimitRule(FraudProperties properties) {
    this.properties = Objects.requireNonNull(properties, "properties must not be null");
  }

  @Override
  public Optional<FraudRejection> evaluate(PaymentRiskContext context) {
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
