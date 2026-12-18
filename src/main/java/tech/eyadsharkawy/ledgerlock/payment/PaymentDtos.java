package tech.eyadsharkawy.ledgerlock.payment;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tech.eyadsharkawy.ledgerlock.fees.ServiceCategory;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;

/** Public request, response, and query DTOs for payment orchestration and support lookup. */
public final class PaymentDtos {

  private PaymentDtos() {}

  /** Bill inquiry quote including bill amount, calculated service fee, and total debit amount. */
  @Schema(description = "Bill inquiry response including fee and total amount breakdown.")
  public record PaymentInquiryResponse(
      @Schema(description = "Biller code", example = "ELECTROCO") String billerCode,
      @Schema(description = "Service code", example = "ELECTRICITY") String serviceCode,
      @Schema(description = "Upstream bill reference", example = "BILL-987654")
          String billReference,
      @Schema(description = "Customer name from biller", example = "Eyad Sharkawy")
          String customerName,
      @Schema(description = "Bill principal amount in EGP", example = "100.00")
          BigDecimal billAmount,
      @Schema(description = "Calculated service fee in EGP", example = "2.50")
          BigDecimal serviceFee,
      @Schema(
              description = "Total amount to hold from wallet (billAmount + serviceFee)",
              example = "102.50")
          BigDecimal totalAmount,
      @Schema(description = "ISO currency code", example = "EGP") String currency) {}

  /** Request payload to initiate and execute a bill payment from a customer wallet. */
  @Schema(description = "Request payload to execute an idempotent bill payment.")
  public record ExecutePaymentRequest(
      @Schema(
              description =
                  "Client idempotency key (can also be passed via Idempotency-Key header)",
              example = "idem-20261217-001")
          String idempotencyKey,
      @Schema(description = "Payer customer UUID") @NotNull UUID payerUserId,
      @Schema(description = "Target biller code", example = "ELECTROCO") @NotBlank String billerCode,
      @Schema(description = "Service category", example = "ELECTRICITY") @NotNull ServiceCategory serviceCategory,
      @Schema(description = "Bill principal amount in EGP", example = "100.00")
          @NotNull @DecimalMin("0.01") BigDecimal billAmount,
      @Schema(
              description = "Primary customer identifier (meter, phone, or account number)",
              example = "12345678")
          String customerIdentifier,
      @Schema(description = "Optional service-specific input field map") Map<String, String> fields,
      @Schema(
              description =
                  "Optional client-supplied payment reference (server-generated if blank)")
          String paymentReference) {}

  /** Audit view of a single payment lifecycle transition. */
  @Schema(description = "One recorded payment state transition.")
  public record PaymentTransitionView(
      @Schema(description = "Previous payment state") PaymentStatus fromStatus,
      @Schema(description = "New payment state") PaymentStatus toStatus,
      @Schema(description = "Reason for transition") String reason,
      @Schema(description = "UTC timestamp of transition") Instant transitionedAt) {}

  /** Audit view of an immutable ledger movement tied to a payment reference. */
  @Schema(description = "Immutable ledger entry associated with the payment.")
  public record PaymentLedgerView(
      @Schema(description = "Ledger entry UUID") UUID id,
      @Schema(description = "Wallet UUID for wallet postings") UUID walletId,
      @Schema(description = "System account code for revenue/expense postings") String accountCode,
      @Schema(description = "Movement type") String entryType,
      @Schema(description = "Movement amount in EGP") BigDecimal amount,
      @Schema(description = "Posting reason") String reason,
      @Schema(description = "Wallet available balance after movement") BigDecimal availableAfter,
      @Schema(description = "Wallet held balance after movement") BigDecimal heldAfter,
      @Schema(description = "UTC timestamp of posting") Instant createdAt) {}

  /** Full payment execution and lookup response including state history and ledger entries. */
  @Schema(description = "Complete payment status, breakdown, state history, and ledger postings.")
  public record PaymentView(
      @Schema(description = "Payment UUID") UUID id,
      @Schema(description = "Unique payment reference", example = "LL-20261217-0001")
          String paymentReference,
      @Schema(description = "Idempotency key") String idempotencyKey,
      @Schema(description = "Payer customer UUID") UUID payerUserId,
      @Schema(description = "Initiating actor UUID (customer or agent)") UUID initiatedByUserId,
      @Schema(description = "Target biller code", example = "ELECTROCO") String billerCode,
      @Schema(description = "Service category") ServiceCategory serviceCategory,
      @Schema(description = "Customer biller identifier") String customerIdentifier,
      @Schema(description = "Bill principal amount in EGP") BigDecimal billAmount,
      @Schema(description = "Service fee in EGP") BigDecimal serviceFee,
      @Schema(description = "Total debited/held amount in EGP") BigDecimal totalAmount,
      @Schema(description = "Agent commission earned in EGP") BigDecimal agentCommission,
      @Schema(description = "Current payment lifecycle status") PaymentStatus status,
      @Schema(description = "Upstream biller transaction reference") String billerTransactionId,
      @Schema(description = "Number of UNKNOWN re-query attempts performed") int retryCount,
      @Schema(description = "Next scheduled UNKNOWN re-query timestamp") Instant nextRetryAt,
      @Schema(description = "True when replayed from an existing idempotency key")
          boolean duplicate,
      @Schema(description = "Fraud/validation rejection code when status is REJECTED")
          String rejectionCode,
      @Schema(description = "Fraud/validation rejection message when status is REJECTED")
          String rejectionMessage,
      @Schema(description = "Ordered lifecycle transition history")
          List<PaymentTransitionView> stateHistory,
      @Schema(description = "Associated immutable ledger postings")
          List<PaymentLedgerView> ledgerEntries) {

    /** Returns a copy of this view tagged with replay and rejection outcome details. */
    public PaymentView withOutcome(boolean isDuplicate, String code, String message) {
      return new PaymentView(
          id,
          paymentReference,
          idempotencyKey,
          payerUserId,
          initiatedByUserId,
          billerCode,
          serviceCategory,
          customerIdentifier,
          billAmount,
          serviceFee,
          totalAmount,
          agentCommission,
          status,
          billerTransactionId,
          retryCount,
          nextRetryAt,
          isDuplicate,
          code,
          message,
          stateHistory,
          ledgerEntries);
    }
  }

  /** Reason payload for customer refund requests and support refund decisions. */
  @Schema(description = "Reason payload for refund request, approval, or rejection.")
  public record RefundReasonRequest(
      @Schema(description = "Non-blank audit reason", example = "Duplicate utility bill charge")
          @NotBlank String reason) {}

  /** Detached payment projection consumed by the reconciliation module. */
  public record ReconciliationPaymentRecord(
      UUID id,
      String paymentReference,
      String billerCode,
      BigDecimal billAmount,
      BigDecimal totalAmount,
      PaymentStatus status,
      String billerTransactionId,
      Instant createdAt) {}

  /** Summary row returned by paginated payment listing. */
  @Schema(description = "Summary of a payment for queue and history views.")
  public record PaymentSummary(
      UUID id,
      String paymentReference,
      UUID payerUserId,
      UUID initiatedByUserId,
      String billerCode,
      ServiceCategory serviceCategory,
      String customerIdentifier,
      BigDecimal billAmount,
      BigDecimal serviceFee,
      BigDecimal totalAmount,
      PaymentStatus status,
      Instant createdAt,
      Instant updatedAt) {}

  /** Paginated list of payment summaries. */
  @Schema(description = "Paginated payment list response.")
  public record PagedPaymentsResponse(
      List<PaymentSummary> items, int page, int size, long totalElements, int totalPages) {}
}
