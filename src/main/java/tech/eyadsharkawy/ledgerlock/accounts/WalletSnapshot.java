package tech.eyadsharkawy.ledgerlock.accounts;

import java.math.BigDecimal;
import java.util.UUID;

/** Read-only wallet balance view shared with other modules. */
public record WalletSnapshot(
    UUID id, UUID userId, BigDecimal availableBalance, BigDecimal heldBalance) {}
