package tech.eyadsharkawy.ledgerlock.accounts;

import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = AuthController.class)
class AccountsExceptionHandler {

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<Map<String, String>> handleValidation(MethodArgumentNotValidException ex) {
    return ResponseEntity.badRequest().body(Map.of("error", "Invalid registration request"));
  }

  @ExceptionHandler(DuplicateAccountException.class)
  ResponseEntity<Map<String, String>> handleDuplicateAccount(DuplicateAccountException ex) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", ex.getMessage()));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  ResponseEntity<Map<String, String>> handleIllegalArgument(IllegalArgumentException ex) {
    String message = ex.getMessage() == null ? "Invalid request" : ex.getMessage();
    return ResponseEntity.badRequest().body(Map.of("error", message));
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  ResponseEntity<Map<String, String>> handleConflict(DataIntegrityViolationException ex) {
    String message = ex.getMostSpecificCause().getMessage();
    if (message != null
        && (message.contains("uq_users_email") || message.contains("uq_users_phone_number"))) {
      return ResponseEntity.status(HttpStatus.CONFLICT)
          .body(Map.of("error", "Email or phone number already registered"));
    }
    throw ex;
  }
}
