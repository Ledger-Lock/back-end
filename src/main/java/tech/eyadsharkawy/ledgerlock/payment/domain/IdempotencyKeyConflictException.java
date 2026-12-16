package tech.eyadsharkawy.ledgerlock.payment.domain;

/** Indicates that an idempotency key was reused for a different payment request. */
public final class IdempotencyKeyConflictException extends RuntimeException {

  /** Creates the conflict exception without exposing the request key. */
  public IdempotencyKeyConflictException() {
    super("Idempotency key is already associated with a different payment request");
  }
}
