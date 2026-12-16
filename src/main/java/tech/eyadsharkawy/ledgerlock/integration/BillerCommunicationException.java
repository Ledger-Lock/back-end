package tech.eyadsharkawy.ledgerlock.integration;

/** Exception thrown when a biller is unreachable or returns a malformed protocol response. */
public class BillerCommunicationException extends RuntimeException {

  /** Creates a communication exception with a detail message and underlying cause. */
  public BillerCommunicationException(String message, Throwable cause) {
    super(message, cause);
  }

  /** Creates a communication exception with a detail message. */
  public BillerCommunicationException(String message) {
    super(message);
  }
}
