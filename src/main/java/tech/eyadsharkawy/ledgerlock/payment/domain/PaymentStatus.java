package tech.eyadsharkawy.ledgerlock.payment.domain;

/** Lifecycle states for a bill payment. */
public enum PaymentStatus {
  INITIATED {
    @Override
    public boolean canTransitionTo(PaymentStatus target) {
      return target == FUNDS_HELD || target == REJECTED;
    }
  },
  FUNDS_HELD {
    @Override
    public boolean canTransitionTo(PaymentStatus target) {
      return target == SENT_TO_BILLER;
    }
  },
  REJECTED,
  SENT_TO_BILLER {
    @Override
    public boolean canTransitionTo(PaymentStatus target) {
      return target == COMPLETED || target == FAILED || target == UNKNOWN;
    }
  },
  COMPLETED {
    @Override
    public boolean canTransitionTo(PaymentStatus target) {
      return target == REFUNDED;
    }
  },
  FAILED {
    @Override
    public boolean canTransitionTo(PaymentStatus target) {
      return target == REFUNDED;
    }
  },
  UNKNOWN {
    @Override
    public boolean canTransitionTo(PaymentStatus target) {
      return target == COMPLETED || target == FAILED || target == UNKNOWN;
    }
  },
  REFUNDED;

  /** Returns whether this state may transition to {@code target}. */
  public boolean canTransitionTo(PaymentStatus target) {
    return false;
  }
}
