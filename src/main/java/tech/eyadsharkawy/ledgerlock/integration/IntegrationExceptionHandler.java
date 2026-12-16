package tech.eyadsharkawy.ledgerlock.integration;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class IntegrationExceptionHandler {

  @ExceptionHandler(BillerRejectedException.class)
  ProblemDetail rejected(BillerRejectedException ex) {
    return problem(HttpStatus.UNPROCESSABLE_CONTENT, ex.errorCode(), ex.getMessage());
  }

  @ExceptionHandler(InquiryNotSupportedException.class)
  ProblemDetail notSupported(InquiryNotSupportedException ex) {
    return problem(HttpStatus.UNPROCESSABLE_CONTENT, "INQUIRY_NOT_SUPPORTED", ex.getMessage());
  }

  @ExceptionHandler(BillerTimeoutException.class)
  ProblemDetail timeout(BillerTimeoutException ex) {
    return problem(HttpStatus.GATEWAY_TIMEOUT, "BILLER_TIMEOUT", ex.getMessage());
  }

  @ExceptionHandler(BillerCommunicationException.class)
  ProblemDetail communication(BillerCommunicationException ex) {
    return problem(HttpStatus.BAD_GATEWAY, "BILLER_UNAVAILABLE", ex.getMessage());
  }

  private static ProblemDetail problem(HttpStatus status, String code, String detail) {
    ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
    pd.setProperty("errorCode", code);
    return pd;
  }
}
