package tech.eyadsharkawy.ledgerlock.accounts;

import java.util.Map;
import java.util.NoSuchElementException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import tech.eyadsharkawy.ledgerlock.accounts.domain.InsufficientFundsException;

@RestControllerAdvice(
    assignableTypes = {
      AuthController.class,
      WalletController.class,
      AccountController.class,
      AdminAccountsController.class
    })
class AccountsExceptionHandler {

  private static final String ERROR_KEY = "error";

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<Map<String, String>> handleValidation() {
    return ResponseEntity.badRequest().body(Map.of(ERROR_KEY, "Invalid request"));
  }

  @ExceptionHandler(InvalidCredentialsException.class)
  ResponseEntity<Map<String, String>> handleInvalidCredentials(InvalidCredentialsException ex) {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(ERROR_KEY, ex.getMessage()));
  }

  @ExceptionHandler(DuplicateAccountException.class)
  ResponseEntity<Map<String, String>> handleDuplicateAccount(DuplicateAccountException ex) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(ERROR_KEY, ex.getMessage()));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  ResponseEntity<Map<String, String>> handleIllegalArgument(IllegalArgumentException ex) {
    String message = ex.getMessage() == null ? "Invalid request" : ex.getMessage();
    return ResponseEntity.badRequest().body(Map.of(ERROR_KEY, message));
  }

  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  ResponseEntity<Map<String, String>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
    return ResponseEntity.badRequest()
        .body(Map.of(ERROR_KEY, "Invalid parameter: " + ex.getName()));
  }

  @ExceptionHandler(NoSuchElementException.class)
  ResponseEntity<Map<String, String>> handleNotFound(NoSuchElementException ex) {
    String message = ex.getMessage() == null ? "Resource not found" : ex.getMessage();
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(ERROR_KEY, message));
  }

  @ExceptionHandler(AccessDeniedException.class)
  ResponseEntity<Map<String, String>> handleAccessDenied(AccessDeniedException ex) {
    String message = ex.getMessage() == null ? "Forbidden" : ex.getMessage();
    return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(ERROR_KEY, message));
  }

  @ExceptionHandler({InsufficientFundsException.class, IllegalStateException.class})
  ResponseEntity<Map<String, String>> handleConflictState(RuntimeException ex) {
    String message = ex.getMessage() == null ? "Conflict" : ex.getMessage();
    return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(ERROR_KEY, message));
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<Map<String, String>> handleConflict(DataIntegrityViolationException ex) {
    String message = ex.getMostSpecificCause().getMessage();
    if (message != null
        && (message.contains("uq_users_email") || message.contains("uq_users_phone_number"))) {
      return ResponseEntity.status(HttpStatus.CONFLICT)
          .body(Map.of(ERROR_KEY, "Email or phone number already registered"));
    }
    if (message != null
        && (message.contains("uq_ledger_payment_movement")
            || message.contains("uq_ledger_topup_reference"))) {
      return ResponseEntity.status(HttpStatus.CONFLICT)
          .body(Map.of(ERROR_KEY, "Duplicate top-up idempotency key"));
    }
    throw ex;
  }
}
