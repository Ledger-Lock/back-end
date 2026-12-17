package tech.eyadsharkawy.ledgerlock.integration;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.Map;

/** Public contract types shared between biller integration and internal orchestration modules. */
public final class BillerContract {

  private BillerContract() {}

  /** Bill inquiry request containing biller/service codes and customer input fields. */
  @Schema(description = "Request payload to inquire current amount due from a biller.")
  public record InquiryRequest(
      @Schema(description = "Target biller code", example = "ELECTROCO") @NotBlank String billerCode,
      @Schema(description = "Target service code", example = "ELECTRICITY") @NotBlank String serviceCode,
      @Schema(
              description = "Service-specific caller input fields",
              example = "{\"meterNumber\":\"1234567890\"}")
          @NotNull Map<String, String> fields) {}

  /** Normalized bill inquiry response returned by a biller adapter. */
  @Schema(description = "Normalized bill inquiry result returned by a biller adapter.")
  public record InquiryResult(
      @Schema(description = "Biller code", example = "ELECTROCO") String billerCode,
      @Schema(description = "Upstream bill reference", example = "BILL-987654")
          String billReference,
      @Schema(description = "Customer name returned by the biller", example = "Eyad Sharkawy")
          String customerName,
      @Schema(description = "Outstanding bill amount due in EGP", example = "350.00")
          BigDecimal amountDue,
      @Schema(description = "ISO currency code", example = "EGP") String currency) {}

  /** Outcome reported by a biller adapter for a payment or status check. */
  @Schema(description = "Normalized outcome reported by a biller adapter.")
  public enum BillerPaymentStatus {
    CONFIRMED,
    REFUSED,
    PENDING,
    UNKNOWN
  }

  /** Payment execution request dispatched to a biller adapter. */
  @Schema(description = "Payment execution request dispatched to a biller adapter.")
  public record BillerPaymentRequest(
      @Schema(description = "LedgerLock payment reference", example = "LL-20261217-0001") @NotBlank String reference,
      @Schema(description = "Target biller code", example = "ELECTROCO") @NotBlank String billerCode,
      @Schema(description = "Target service code", example = "ELECTRICITY") @NotBlank String serviceCode,
      @Schema(
              description = "Service-specific caller input fields",
              example = "{\"meterNumber\":\"1234567890\"}")
          @NotNull Map<String, String> fields,
      @Schema(description = "Bill principal amount in EGP", example = "350.00")
          @NotNull @DecimalMin("0.01") BigDecimal amount) {}

  /** Normalized payment execution or status-query response from a biller adapter. */
  @Schema(description = "Normalized biller payment or status-query result.")
  public record BillerPaymentResult(
      @Schema(description = "LedgerLock payment reference", example = "LL-20261217-0001")
          String reference,
      @Schema(description = "Normalized biller outcome") BillerPaymentStatus status,
      @Schema(description = "Upstream biller transaction reference", example = "ELC-100042")
          String billerReference,
      @Schema(description = "Upstream error code when refused or unknown") String errorCode,
      @Schema(description = "Human-readable status or error message") String message) {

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
