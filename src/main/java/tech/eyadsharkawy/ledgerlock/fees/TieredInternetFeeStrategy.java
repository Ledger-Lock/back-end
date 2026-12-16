package tech.eyadsharkawy.ledgerlock.fees;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Set;

final class TieredInternetFeeStrategy implements FeeStrategy {

  private static final Set<ServiceCategory> CATEGORIES = Set.of(ServiceCategory.INTERNET);

  private final BigDecimal tierThreshold;
  private final BigDecimal lowTierFee;
  private final BigDecimal highTierFee;

  TieredInternetFeeStrategy(
      BigDecimal tierThreshold, BigDecimal lowTierFee, BigDecimal highTierFee) {
    this.tierThreshold = positive(tierThreshold, "tierThreshold");
    this.lowTierFee = positive(lowTierFee, "lowTierFee");
    this.highTierFee = positive(highTierFee, "highTierFee");
    if (this.highTierFee.compareTo(this.lowTierFee) < 0) {
      throw new IllegalArgumentException("highTierFee must not be less than lowTierFee");
    }
  }

  @Override
  public Set<ServiceCategory> supportedCategories() {
    return CATEGORIES;
  }

  @Override
  public BigDecimal calculate(BigDecimal billAmount) {
    return billAmount.compareTo(tierThreshold) <= 0 ? lowTierFee : highTierFee;
  }

  private static BigDecimal positive(BigDecimal value, String name) {
    if (value == null || value.compareTo(BigDecimal.ZERO) <= 0) {
      throw new IllegalArgumentException(name + " must be positive");
    }
    return value.setScale(2, RoundingMode.HALF_UP);
  }
}
