package tech.eyadsharkawy.ledgerlock.accounts.domain;

/** Immutable wallet and platform accounting movement types. */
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
