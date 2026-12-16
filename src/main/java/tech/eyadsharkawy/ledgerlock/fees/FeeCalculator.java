package tech.eyadsharkawy.ledgerlock.fees;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Calculates service fees and promotional fee waivers for bill inquiries. */
public final class FeeCalculator {

  private final Map<ServiceCategory, FeeStrategy> strategies;
  private final PromotionService promotionService;
  private final Clock clock;

  FeeCalculator(List<FeeStrategy> strategies, PromotionService promotionService, Clock clock) {
    Objects.requireNonNull(strategies, "strategies must not be null");
    this.promotionService =
        Objects.requireNonNull(promotionService, "promotionService must not be null");
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
    Map<ServiceCategory, FeeStrategy> strategyByCategory = new HashMap<>();
    for (FeeStrategy strategy : strategies) {
      for (ServiceCategory category : strategy.supportedCategories()) {
        if (strategyByCategory.putIfAbsent(category, strategy) != null) {
          throw new IllegalArgumentException("Multiple fee strategies configured for " + category);
        }
      }
    }
    this.strategies = Map.copyOf(strategyByCategory);
  }

  /** Returns the bill, fee, total, and whether a promotion waived the fee. */
  public FeeBreakdown calculate(
      String billerCode, ServiceCategory category, BigDecimal billAmount) {
    if (billerCode == null || billerCode.isBlank()) {
      throw new IllegalArgumentException("billerCode must not be blank");
    }
    Objects.requireNonNull(category, "category must not be null");
    Objects.requireNonNull(billAmount, "billAmount must not be null");
    BigDecimal normalizedBillAmount = billAmount.setScale(2, java.math.RoundingMode.HALF_UP);
    if (normalizedBillAmount.compareTo(BigDecimal.ZERO) <= 0) {
      throw new IllegalArgumentException("billAmount must be positive");
    }

    FeeStrategy strategy = strategyFor(category);
    boolean promotionApplied =
        promotionService.hasActivePromotion(billerCode.trim(), clock.instant());
    BigDecimal serviceFee =
        promotionApplied ? BigDecimal.ZERO.setScale(2) : strategy.calculate(normalizedBillAmount);
    return new FeeBreakdown(normalizedBillAmount, serviceFee, promotionApplied);
  }

  private FeeStrategy strategyFor(ServiceCategory category) {
    FeeStrategy strategy = strategies.get(category);
    if (strategy == null) {
      throw new IllegalArgumentException("No fee strategy configured for " + category);
    }
    return strategy;
  }
}
