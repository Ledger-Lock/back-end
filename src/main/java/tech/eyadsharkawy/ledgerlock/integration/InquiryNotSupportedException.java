package tech.eyadsharkawy.ledgerlock.integration;

/** Exception thrown when live bill inquiry is requested for a biller without inquiry support. */
public class InquiryNotSupportedException extends RuntimeException {

  /** Creates an exception explaining why live inquiry is unsupported for the biller. */
  public InquiryNotSupportedException(String message) {
    super(message);
  }
}
