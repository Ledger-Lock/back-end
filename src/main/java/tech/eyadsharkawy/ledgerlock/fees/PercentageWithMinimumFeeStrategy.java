package tech.eyadsharkawy.ledgerlock.fees;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Set;

final class PercentageWithMinimumFeeStrategy implements FeeStrategy {

  private static final Set<ServiceCategory> CATEGORIES = Set.of(ServiceCategory.MOBILE_TOPUP);
  private static final int MONEY_SCALE = 2;

  private final BigDecimal percentageRate;
  private final BigDecimal minimumFee;

  PercentageWithMinimumFeeStrategy(BigDecimal percentageRate, BigDecimal minimumFee) {
    if (percentageRate == null
        || percentageRate.compareTo(BigDecimal.ZERO) <= 0
        || percentageRate.compareTo(BigDecimal.ONE) > 0) {
      throw new IllegalArgumentException("percentageRate must be greater than 0 and at most 1");
    }
    if (minimumFee == null || minimumFee.compareTo(BigDecimal.ZERO) <= 0) {
      throw new IllegalArgumentException("minimumFee must be positive");
    }
    this.percentageRate = percentageRate;
    this.minimumFee = minimumFee.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
  }

  @Override
  public Set<ServiceCategory> supportedCategories() {
    return CATEGORIES;
  }

  @Override
  public BigDecimal calculate(BigDecimal billAmount) {
    BigDecimal percentageFee =
        billAmount.multiply(percentageRate).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    return percentageFee.max(minimumFee);
  }
}
