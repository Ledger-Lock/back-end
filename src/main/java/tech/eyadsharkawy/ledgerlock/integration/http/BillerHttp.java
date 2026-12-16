package tech.eyadsharkawy.ledgerlock.integration.http;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.function.Supplier;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;
import tech.eyadsharkawy.ledgerlock.integration.BillerCommunicationException;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerRejectedException;
import tech.eyadsharkawy.ledgerlock.integration.BillerTimeoutException;

/** Transport-error translation helpers shared by HTTP-based biller adapters. */
public final class BillerHttp {

  private static final String HTTP_ERROR_PREFIX = "HTTP_";

  private BillerHttp() {}

  /**
   * Executes an HTTP call and translates transport failures into timeout or communication errors.
   */
  public static <T> T translate(String billerCode, Supplier<T> call) {
    try {
      return call.get();
    } catch (ResourceAccessException ex) {
      if (isTimeout(ex)) {
        throw new BillerTimeoutException(billerCode, ex);
      }
      throw new BillerCommunicationException("Biller " + billerCode + " is unreachable", ex);
    }
  }

  static boolean isTimeout(Throwable throwable) {
    for (Throwable current = throwable;
        current != null;
        current = current.getCause() == current ? null : current.getCause()) {
      if (current instanceof HttpTimeoutException || current instanceof SocketTimeoutException) {
        return true;
      }
    }
    return false;
  }

  /** Maps 4xx responses to {@code REFUSED} and 5xx responses to {@code UNKNOWN}. */
  public static BillerPaymentResult paymentFromHttpError(
      String reference, RestClientResponseException ex) {
    int status = ex.getStatusCode().value();
    if (ex.getStatusCode().is4xxClientError()) {
      return BillerPaymentResult.refused(
          reference, HTTP_ERROR_PREFIX + status, "The biller rejected the request");
    }
    return BillerPaymentResult.unknown(
        reference, HTTP_ERROR_PREFIX + status, "The biller failed to answer correctly");
  }

  /** Maps HTTP error responses during inquiry to explicit rejections or transport failures. */
  public static RuntimeException inquiryFromHttpError(
      String billerCode, RestClientResponseException ex) {
    int status = ex.getStatusCode().value();
    if (status == 404) {
      return new BillerRejectedException("BILL_NOT_FOUND", "No bill found for this input");
    }
    if (ex.getStatusCode().is4xxClientError()) {
      return new BillerRejectedException(
          HTTP_ERROR_PREFIX + status, "The biller rejected the inquiry");
    }
    return new BillerCommunicationException("Biller " + billerCode + " failed with HTTP " + status);
  }
}
