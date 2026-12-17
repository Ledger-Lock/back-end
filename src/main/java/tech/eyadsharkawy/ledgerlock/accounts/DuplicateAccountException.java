package tech.eyadsharkawy.ledgerlock.accounts;

/** Raised when registering an account with an email or phone number that already exists. */
public final class DuplicateAccountException extends RuntimeException {

  /** Creates a duplicate-account conflict exception with the given detail message. */
  public DuplicateAccountException(String message) {
    super(message);
  }
}
