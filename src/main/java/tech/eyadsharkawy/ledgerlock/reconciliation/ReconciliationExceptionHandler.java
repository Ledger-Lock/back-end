package tech.eyadsharkawy.ledgerlock.reconciliation;

import java.util.NoSuchElementException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import tech.eyadsharkawy.ledgerlock.catalog.BillerNotFoundException;

@RestControllerAdvice(assignableTypes = ReconciliationController.class)
class ReconciliationExceptionHandler {

  @ExceptionHandler(AccessDeniedException.class)
  ProblemDetail accessDenied(AccessDeniedException ex) {
    return problem(HttpStatus.FORBIDDEN, "FORBIDDEN", ex.getMessage());
  }

  @ExceptionHandler({NoSuchElementException.class, BillerNotFoundException.class})
  ProblemDetail notFound(RuntimeException ex) {
    return problem(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage());
  }

  @ExceptionHandler(IllegalArgumentException.class)
  ProblemDetail badRequest(IllegalArgumentException ex) {
    return problem(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", ex.getMessage());
  }

  private static ProblemDetail problem(HttpStatus status, String code, String detail) {
    ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
    pd.setProperty("errorCode", code);
    return pd;
  }
}
