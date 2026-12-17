package tech.eyadsharkawy.ledgerlock.reconciliation;

/** Classification of mismatches detected during biller settlement reconciliation. */
public enum DiscrepancyType {
  MISSING_IN_LEDGERLOCK,
  MISSING_IN_BILLER_FILE,
  STATUS_MISMATCH,
  AMOUNT_MISMATCH
}
