package tech.eyadsharkawy.ledgerlock.accounts;

import java.math.BigDecimal;
import java.util.UUID;

/** Read-only wallet balance view shared with other modules. */
public record WalletSnapshot(
    UUID id, UUID userId, String currency, BigDecimal availableBalance, BigDecimal heldBalance) {

  /** Convenience constructor defaulting currency to EGP for existing callers. */
  public WalletSnapshot(UUID id, UUID userId, BigDecimal availableBalance, BigDecimal heldBalance) {
    this(id, userId, "EGP", availableBalance, heldBalance);
  }
}
