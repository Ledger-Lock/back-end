package tech.eyadsharkawy.ledgerlock.catalog;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class CatalogExceptionHandler {

  @ExceptionHandler(BillerNotFoundException.class)
  ProblemDetail notFound(BillerNotFoundException ex) {
    return problem(HttpStatus.NOT_FOUND, "NOT_FOUND", ex.getMessage());
  }

  @ExceptionHandler(BillerValidationException.class)
  ProblemDetail validation(BillerValidationException ex) {
    ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", ex.getMessage());
    pd.setProperty("errors", ex.errors());
    return pd;
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ProblemDetail invalidBody(MethodArgumentNotValidException ex) {
    List<String> errors =
        ex.getBindingResult().getFieldErrors().stream()
            .map(field -> field.getField() + " " + field.getDefaultMessage())
            .toList();
    ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Invalid request body");
    pd.setProperty("errors", errors);
    return pd;
  }

  private static ProblemDetail problem(HttpStatus status, String code, String detail) {
    ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
    pd.setProperty("errorCode", code);
    return pd;
  }
}
