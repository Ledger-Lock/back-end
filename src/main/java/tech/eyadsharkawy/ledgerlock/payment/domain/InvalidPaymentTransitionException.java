package tech.eyadsharkawy.ledgerlock.payment.domain;

/** Raised when a payment attempts a transition that is not part of its lifecycle. */
public class InvalidPaymentTransitionException extends IllegalStateException {

  public InvalidPaymentTransitionException(PaymentStatus fromStatus, PaymentStatus toStatus) {
    super("Payment cannot transition from " + fromStatus + " to " + toStatus);
  }
}
