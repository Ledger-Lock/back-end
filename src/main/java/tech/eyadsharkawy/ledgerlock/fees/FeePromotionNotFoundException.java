package tech.eyadsharkawy.ledgerlock.fees;

import java.util.UUID;

class FeePromotionNotFoundException extends RuntimeException {

  FeePromotionNotFoundException(UUID promotionId) {
    super("Promotion not found: " + promotionId);
  }
}
