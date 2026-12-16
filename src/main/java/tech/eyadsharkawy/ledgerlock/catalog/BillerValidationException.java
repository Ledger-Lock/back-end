package tech.eyadsharkawy.ledgerlock.catalog;

import java.util.List;

/** Exception thrown when a catalog mutation or biller input fails domain validation. */
public class BillerValidationException extends RuntimeException {

  private final List<String> errors;

  /** Creates a validation exception without field-level error details. */
  public BillerValidationException(String message) {
    this(message, List.of());
  }

  /** Creates a validation exception with an immutable list of field-level error messages. */
  public BillerValidationException(String message, List<String> errors) {
    super(message);
    this.errors = errors == null ? List.of() : List.copyOf(errors);
  }

  /** Returns the immutable list of validation error messages. */
  public List<String> errors() {
    return errors;
  }
}
