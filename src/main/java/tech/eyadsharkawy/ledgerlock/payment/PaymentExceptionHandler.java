package tech.eyadsharkawy.ledgerlock.payment;

import java.util.List;
import java.util.NoSuchElementException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import tech.eyadsharkawy.ledgerlock.catalog.BillerNotFoundException;
import tech.eyadsharkawy.ledgerlock.catalog.BillerValidationException;
import tech.eyadsharkawy.ledgerlock.payment.domain.IdempotencyKeyConflictException;
import tech.eyadsharkawy.ledgerlock.payment.domain.InvalidPaymentTransitionException;

@RestControllerAdvice(assignableTypes = PaymentController.class)
class PaymentExceptionHandler {

  private static final String ERROR_VALIDATION = "VALIDATION_ERROR";

  @ExceptionHandler(IdempotencyKeyConflictException.class)
  ProblemDetail idempotencyConflict(IdempotencyKeyConflictException ex) {
    return problem(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT", ex.getMessage());
  }

  @ExceptionHandler(InvalidPaymentTransitionException.class)
  ProblemDetail invalidTransition(InvalidPaymentTransitionException ex) {
    return problem(HttpStatus.CONFLICT, "INVALID_PAYMENT_TRANSITION", ex.getMessage());
  }

  @ExceptionHandler(AccessDeniedException.class)
  ProblemDetail accessDenied(AccessDeniedException ex) {
    return problem(HttpStatus.FORBIDDEN, "FORBIDDEN", ex.getMessage());
  }

  @ExceptionHandler({NoSuchElementException.class, BillerNotFoundException.class})
  ProblemDetail notFound(RuntimeException ex) {
    return problem(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage());
  }

  @ExceptionHandler(BillerValidationException.class)
  ProblemDetail billerValidation(BillerValidationException ex) {
    ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, ERROR_VALIDATION, ex.getMessage());
    pd.setProperty("errors", ex.errors());
    return pd;
  }

  @ExceptionHandler(IllegalArgumentException.class)
  ProblemDetail badRequest(IllegalArgumentException ex) {
    return problem(HttpStatus.BAD_REQUEST, ERROR_VALIDATION, ex.getMessage());
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ProblemDetail invalidBody(MethodArgumentNotValidException ex) {
    List<String> errors =
        ex.getBindingResult().getFieldErrors().stream()
            .map(field -> field.getField() + " " + field.getDefaultMessage())
            .toList();
    ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, ERROR_VALIDATION, "Invalid request body");
    pd.setProperty("errors", errors);
    return pd;
  }

  private static ProblemDetail problem(HttpStatus status, String code, String detail) {
    ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
    pd.setProperty("errorCode", code);
    return pd;
  }
}
