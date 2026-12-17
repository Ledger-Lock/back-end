package tech.eyadsharkawy.ledgerlock.accounts;

/** Raised when login credentials are invalid or the account is inactive. */
public final class InvalidCredentialsException extends RuntimeException {

  /** Creates a generic authentication failure exception without enumerating users. */
  public InvalidCredentialsException() {
    super("Invalid email or password");
  }
}
