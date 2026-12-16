package tech.eyadsharkawy.ledgerlock.fees;

import java.time.Instant;

/** Resolves whether a biller has an active fee-waiver promotion at a given instant. */
interface PromotionService {

  boolean hasActivePromotion(String billerCode, Instant instant);
}
