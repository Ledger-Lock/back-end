package tech.eyadsharkawy.ledgerlock.accounts.domain;

/** Raised when a wallet cannot cover a hold, capture, release, or debit. */
public final class InsufficientFundsException extends RuntimeException {

  /** Creates an insufficient-funds error for a wallet operation. */
  public InsufficientFundsException(String message) {
    super(message);
  }
}
