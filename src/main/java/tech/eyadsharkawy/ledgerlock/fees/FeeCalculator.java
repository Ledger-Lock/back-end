package tech.eyadsharkawy.ledgerlock.fees;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Calculates service fees, agent commissions, and promotional fee waivers for bill payments. */
public final class FeeCalculator {

  private static final int MONEY_SCALE = 2;
  private static final BigDecimal ZERO_EGP =
      BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.HALF_UP);

  private final Map<ServiceCategory, FeeStrategy> strategies;
  private final PromotionService promotionService;
  private final BigDecimal agentCommissionRate;
  private final Clock clock;

  FeeCalculator(
      List<FeeStrategy> strategies,
      PromotionService promotionService,
      BigDecimal agentCommissionRate,
      Clock clock) {
    Objects.requireNonNull(strategies, "strategies must not be null");
    this.promotionService =
        Objects.requireNonNull(promotionService, "promotionService must not be null");
    if (agentCommissionRate == null
        || agentCommissionRate.compareTo(BigDecimal.ZERO) <= 0
        || agentCommissionRate.compareTo(BigDecimal.ONE) > 0) {
      throw new IllegalArgumentException(
          "agentCommissionRate must be greater than 0 and at most 1");
    }
    this.agentCommissionRate = agentCommissionRate;
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
    Map<ServiceCategory, FeeStrategy> strategyByCategory = new EnumMap<>(ServiceCategory.class);
    for (FeeStrategy strategy : strategies) {
      for (ServiceCategory category : strategy.supportedCategories()) {
        if (strategyByCategory.putIfAbsent(category, strategy) != null) {
          throw new IllegalArgumentException("Multiple fee strategies configured for " + category);
        }
      }
    }
    this.strategies = Map.copyOf(strategyByCategory);
  }

  /** Returns the bill, fee, total, and promotion status for a customer payment. */
  public FeeBreakdown calculate(
      String billerCode, ServiceCategory category, BigDecimal billAmount) {
    return calculate(billerCode, category, billAmount, false);
  }

  /** Returns the bill, fee, agent commission, total, and promotion status for a payment. */
  public FeeBreakdown calculate(
      String billerCode, ServiceCategory category, BigDecimal billAmount, boolean isAgent) {
    if (billerCode == null || billerCode.isBlank()) {
      throw new IllegalArgumentException("billerCode must not be blank");
    }
    Objects.requireNonNull(category, "category must not be null");
    Objects.requireNonNull(billAmount, "billAmount must not be null");
    BigDecimal normalizedBillAmount = billAmount.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    if (normalizedBillAmount.compareTo(BigDecimal.ZERO) <= 0) {
      throw new IllegalArgumentException("billAmount must be positive");
    }

    FeeStrategy strategy = strategyFor(category);
    boolean promotionApplied =
        promotionService.hasActivePromotion(billerCode.trim(), clock.instant());
    BigDecimal serviceFee = promotionApplied ? ZERO_EGP : strategy.calculate(normalizedBillAmount);
    BigDecimal agentCommission =
        isAgent && !promotionApplied
            ? serviceFee.multiply(agentCommissionRate).setScale(MONEY_SCALE, RoundingMode.HALF_UP)
            : ZERO_EGP;
    return new FeeBreakdown(normalizedBillAmount, serviceFee, agentCommission, promotionApplied);
  }

  private FeeStrategy strategyFor(ServiceCategory category) {
    FeeStrategy strategy = strategies.get(category);
    if (strategy == null) {
      throw new IllegalArgumentException("No fee strategy configured for " + category);
    }
    return strategy;
  }
}
