package tech.eyadsharkawy.ledgerlock.fees;

import java.time.Instant;
import java.util.List;

/** Configuration-backed promotion lookup for biller fee waivers. */
final class ConfiguredPromotionService implements PromotionService {

  private final List<Promotion> promotions;

  ConfiguredPromotionService(List<Promotion> promotions) {
    this.promotions = List.copyOf(promotions);
  }

  @Override
  public boolean hasActivePromotion(String billerCode, Instant instant) {
    return promotions.stream().anyMatch(promotion -> promotion.appliesTo(billerCode, instant));
  }
}
