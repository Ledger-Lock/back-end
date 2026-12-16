package tech.eyadsharkawy.ledgerlock.fees;

import java.time.Instant;
import java.util.List;

/** Resolves whether a biller has an active fee-waiver promotion at a given instant. */
final class PromotionService {

  private final List<Promotion> promotions;

  PromotionService(List<Promotion> promotions) {
    this.promotions = List.copyOf(promotions);
  }

  boolean hasActivePromotion(String billerCode, Instant instant) {
    return promotions.stream().anyMatch(promotion -> promotion.appliesTo(billerCode, instant));
  }
}
