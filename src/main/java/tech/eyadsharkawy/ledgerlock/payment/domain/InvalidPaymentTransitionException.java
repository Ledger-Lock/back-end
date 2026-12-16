package tech.eyadsharkawy.ledgerlock.payment.domain;

/** Raised when a payment attempts a transition that is not part of its lifecycle. */
public class InvalidPaymentTransitionException extends IllegalStateException {

  /** Creates an exception for an illegal state transition. */
  public InvalidPaymentTransitionException(PaymentStatus fromStatus, PaymentStatus toStatus) {
    super("Payment cannot transition from " + fromStatus + " to " + toStatus);
  }

  /** Creates an exception for an illegal state transition with additional context. */
  public InvalidPaymentTransitionException(
      PaymentStatus fromStatus, PaymentStatus toStatus, String details) {
    super("Payment cannot transition from " + fromStatus + " to " + toStatus + ": " + details);
  }
}
