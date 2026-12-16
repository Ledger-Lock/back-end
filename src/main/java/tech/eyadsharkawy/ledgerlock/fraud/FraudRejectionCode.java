package tech.eyadsharkawy.ledgerlock.fraud;

/** Stable machine-readable reasons for rejecting a payment before funds are held. */
public enum FraudRejectionCode {
  ACCOUNT_INACTIVE,
  ACCOUNT_MANUALLY_BLOCKED,
  ACCOUNT_TEMPORARILY_BLOCKED,
  VELOCITY_LIMIT_EXCEEDED,
  SINGLE_LIMIT_EXCEEDED,
  DAILY_LIMIT_EXCEEDED,
  INSUFFICIENT_FUNDS
}
