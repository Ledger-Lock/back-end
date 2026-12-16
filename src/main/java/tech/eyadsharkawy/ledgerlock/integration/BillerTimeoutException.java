package tech.eyadsharkawy.ledgerlock.integration;

/** Exception thrown when a biller does not respond within the configured timeout. */
public class BillerTimeoutException extends RuntimeException {

  private final String billerCode;

  /** Creates a timeout exception for the specified biller and cause. */
  public BillerTimeoutException(String billerCode, Throwable cause) {
    super("Biller " + billerCode + " did not answer in time", cause);
    this.billerCode = billerCode;
  }

  /** Returns the code of the biller that timed out. */
  public String billerCode() {
    return billerCode;
  }
}
