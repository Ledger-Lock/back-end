package tech.eyadsharkawy.ledgerlock.fees;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Set;

final class FixedFeeStrategy implements FeeStrategy {

  private static final Set<ServiceCategory> CATEGORIES =
      Set.of(ServiceCategory.ELECTRICITY, ServiceCategory.WATER);

  private final BigDecimal fee;

  FixedFeeStrategy(BigDecimal fee) {
    this.fee = normalizePositive(fee, "fee");
  }

  @Override
  public Set<ServiceCategory> supportedCategories() {
    return CATEGORIES;
  }

  @Override
  public BigDecimal calculate(BigDecimal billAmount) {
    return fee;
  }

  private static BigDecimal normalizePositive(BigDecimal amount, String name) {
    if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
      throw new IllegalArgumentException(name + " must be positive");
    }
    return amount.setScale(2, RoundingMode.HALF_UP);
  }
}
