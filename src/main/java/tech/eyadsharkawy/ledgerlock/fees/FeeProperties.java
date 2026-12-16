package tech.eyadsharkawy.ledgerlock.fees;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Externalized fee tiers, agent commission rate, and biller promotion windows. */
@ConfigurationProperties(prefix = "ledgerlock.fees")
record FeeProperties(
    BigDecimal fixedFee,
    BigDecimal agentCommissionRate,
    Mobile mobile,
    Internet internet,
    List<PromotionProperties> promotions) {

  FeeProperties {
    positive(fixedFee, "fixedFee");
    rate(agentCommissionRate, "agentCommissionRate");
    Objects.requireNonNull(mobile, "mobile fee configuration must not be null");
    Objects.requireNonNull(internet, "internet fee configuration must not be null");
    promotions = promotions == null ? List.of() : List.copyOf(promotions);
  }

  record Mobile(BigDecimal percentageRate, BigDecimal minimumFee) {
    Mobile {
      rate(percentageRate, "mobile.percentageRate");
      positive(minimumFee, "mobile.minimumFee");
    }
  }

  record Internet(BigDecimal tierThreshold, BigDecimal lowTierFee, BigDecimal highTierFee) {
    Internet {
      positive(tierThreshold, "internet.tierThreshold");
      positive(lowTierFee, "internet.lowTierFee");
      positive(highTierFee, "internet.highTierFee");
      if (highTierFee.compareTo(lowTierFee) < 0) {
        throw new IllegalArgumentException("internet.highTierFee must not be less than lowTierFee");
      }
    }
  }

  record PromotionProperties(String billerCode, Instant startsAt, Instant endsAt) {
    PromotionProperties {
      billerCode = Promotion.validateAndNormalizeBillerCode(billerCode, startsAt, endsAt);
    }

    Promotion toPromotion() {
      return new Promotion(billerCode, startsAt, endsAt);
    }
  }

  private static void positive(BigDecimal value, String name) {
    if (value == null || value.compareTo(BigDecimal.ZERO) <= 0) {
      throw new IllegalArgumentException(name + " must be positive");
    }
  }

  private static void rate(BigDecimal value, String name) {
    if (value == null
        || value.compareTo(BigDecimal.ZERO) <= 0
        || value.compareTo(BigDecimal.ONE) > 0) {
      throw new IllegalArgumentException(name + " must be greater than 0 and at most 1");
    }
  }
}
