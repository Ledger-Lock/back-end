package tech.eyadsharkawy.ledgerlock.integration;

/** Exception thrown when a biller explicitly rejects an inquiry or payment request. */
public class BillerRejectedException extends RuntimeException {

  private final String errorCode;

  /** Creates a rejection exception carrying the biller error code and customer-facing message. */
  public BillerRejectedException(String errorCode, String message) {
    super(message);
    this.errorCode = errorCode;
  }

  /** Returns the biller-specific rejection error code. */
  public String errorCode() {
    return errorCode;
  }
}
