package tech.eyadsharkawy.ledgerlock.accounts.domain;

import io.swagger.v3.oas.annotations.media.Schema;

/** Immutable wallet and platform accounting movement types. */
@Schema(description = "Immutable wallet and platform ledger movement type.")
public enum LedgerEntryType {
  TOP_UP,
  HOLD,
  RELEASE,
  CAPTURE,
  FEE_REVENUE,
  AGENT_COMMISSION,
  COMMISSION_REVERSAL,
  COMMISSION_RECOVERY,
  REFUND
}
