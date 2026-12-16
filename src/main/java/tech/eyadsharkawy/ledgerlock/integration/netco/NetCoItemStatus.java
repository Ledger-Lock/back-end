package tech.eyadsharkawy.ledgerlock.integration.netco;

/** Lifecycle states for a payment queued in a NetCo daily CSV batch. */
public enum NetCoItemStatus {
  QUEUED,
  SENT,
  PAID,
  FAILED
}
