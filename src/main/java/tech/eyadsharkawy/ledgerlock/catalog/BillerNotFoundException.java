package tech.eyadsharkawy.ledgerlock.catalog;

/** Exception thrown when a requested biller or service does not exist in the catalog. */
public class BillerNotFoundException extends RuntimeException {

  /** Creates a new not-found exception with the given detail message. */
  public BillerNotFoundException(String message) {
    super(message);
  }
}
