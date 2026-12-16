package tech.eyadsharkawy.ledgerlock.integration;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.Map;

/** Public contract types shared between biller integration and internal orchestration modules. */
public final class BillerContract {

  private BillerContract() {}

  /** Bill inquiry request containing biller/service codes and customer input fields. */
  public record InquiryRequest(
      @NotBlank String billerCode,
      @NotBlank String serviceCode,
      @NotNull Map<String, String> fields) {}

  /** Normalized bill inquiry response returned by a biller adapter. */
  public record InquiryResult(
      String billerCode,
      String billReference,
      String customerName,
      BigDecimal amountDue,
      String currency) {}

  /** Outcome reported by a biller adapter for a payment or status check. */
  public enum BillerPaymentStatus {
    CONFIRMED,
    REFUSED,
    PENDING,
    UNKNOWN
  }

  /** Payment execution request dispatched to a biller adapter. */
  public record BillerPaymentRequest(
      @NotBlank String reference,
      @NotBlank String billerCode,
      @NotBlank String serviceCode,
      @NotNull Map<String, String> fields,
      @NotNull @DecimalMin("0.01") BigDecimal amount) {}

  /** Normalized payment execution or status-query response from a biller adapter. */
  public record BillerPaymentResult(
      String reference,
      BillerPaymentStatus status,
      String billerReference,
      String errorCode,
      String message) {

    /** Builds a confirmed biller payment result. */
    public static BillerPaymentResult confirmed(String reference, String billerReference) {
      return new BillerPaymentResult(
          reference, BillerPaymentStatus.CONFIRMED, billerReference, null, null);
    }

    /** Builds an explicitly refused biller payment result. */
    public static BillerPaymentResult refused(String reference, String errorCode, String message) {
      return new BillerPaymentResult(
          reference, BillerPaymentStatus.REFUSED, null, errorCode, message);
    }

    /** Builds a pending asynchronous biller payment result. */
    public static BillerPaymentResult pending(String reference, String billerReference) {
      return new BillerPaymentResult(
          reference, BillerPaymentStatus.PENDING, billerReference, null, null);
    }

    /**
     * Builds an unknown/inconclusive biller payment result requiring re-query or reconciliation.
     */
    public static BillerPaymentResult unknown(String reference, String errorCode, String message) {
      return new BillerPaymentResult(
          reference, BillerPaymentStatus.UNKNOWN, null, errorCode, message);
    }
  }
}
