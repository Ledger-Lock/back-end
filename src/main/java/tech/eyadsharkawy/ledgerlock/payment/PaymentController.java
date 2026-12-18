package tech.eyadsharkawy.ledgerlock.payment;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryRequest;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.ExecutePaymentRequest;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PagedPaymentsResponse;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentInquiryResponse;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentSummary;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentView;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.RefundReasonRequest;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;

@RestController
@RequestMapping("/api/v1/payments")
@Tag(
    name = "Payments",
    description =
        "Bill inquiry with fee calculation, idempotent bill payments, support lookup, and refund"
            + " workflows.")
class PaymentController {

  private static final String MEDIA_PROBLEM_JSON = "application/problem+json";
  private static final String DESC_VALIDATION_ERROR = "Invalid request or field validation error";
  private static final String DESC_PAYMENT_NOT_FOUND = "Payment reference not found";
  private static final String DESC_FORBIDDEN = "Authenticated actor lacks required role";
  private static final String DESC_TRANSITION_CONFLICT =
      "Payment is not in a valid state for this action";

  private final PaymentOrchestrationService orchestrationService;
  private final PaymentQueryService queryService;
  private final PaymentExecutionService executionService;
  private final SecurityActorProvider actorProvider;

  PaymentController(
      PaymentOrchestrationService orchestrationService,
      PaymentQueryService queryService,
      PaymentExecutionService executionService,
      SecurityActorProvider actorProvider) {
    this.orchestrationService = orchestrationService;
    this.queryService = queryService;
    this.executionService = executionService;
    this.actorProvider = actorProvider;
  }

  @PostMapping("/inquiries")
  @Operation(
      summary = "Inquire bill with fee quote",
      description =
          "Queries the upstream biller and returns billAmount, calculated serviceFee, and"
              + " totalAmount.")
  @ApiResponse(responseCode = "200", description = "Bill inquiry quote returned")
  @ApiResponse(
      responseCode = "400",
      description = DESC_VALIDATION_ERROR,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "Biller or service not found",
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  PaymentInquiryResponse inquire(
      @Valid @RequestBody InquiryRequest request,
      @Parameter(description = "Whether the inquiry is initiated by a retail agent")
          @RequestParam(defaultValue = "false")
          boolean agentInitiated) {
    return orchestrationService.inquire(request, agentInitiated);
  }

  @PostMapping
  @Operation(
      summary = "Execute bill payment",
      description =
          "Executes fraud checks, holds wallet funds, dispatches payment to the biller, and"
              + " settles or schedules retry idempotently.")
  @ApiResponse(responseCode = "201", description = "Payment completed and settled")
  @ApiResponse(
      responseCode = "200",
      description = "Idempotent replay of an earlier request or confirmed refusal")
  @ApiResponse(
      responseCode = "202",
      description = "Payment accepted and awaiting async callback or UNKNOWN re-query")
  @ApiResponse(
      responseCode = "400",
      description = DESC_VALIDATION_ERROR,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "403",
      description = DESC_FORBIDDEN,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "409",
      description = "Idempotency-Key reused with mismatched payload",
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "422",
      description = "Payment rejected by fraud rules or insufficient funds")
  ResponseEntity<PaymentView> execute(
      @Parameter(description = "Unique idempotency key for safe retries")
          @RequestHeader(value = "Idempotency-Key", required = false)
          String idempotencyKey,
      @Valid @RequestBody ExecutePaymentRequest request) {
    PaymentView view = orchestrationService.executePayment(request, idempotencyKey);
    HttpStatus status = resolveStatus(view);
    return ResponseEntity.status(status).body(view);
  }

  @GetMapping
  @Operation(
      summary = "List payments with optional filters",
      description =
          "Returns a paginated list of payments filtered by optional status and billerCode."
              + " SUPPORT and ADMIN see all matching payments; CUSTOMER and AGENT see only their"
              + " own payments.")
  @ApiResponse(responseCode = "200", description = "Paged payments retrieved")
  @ApiResponse(
      responseCode = "400",
      description = DESC_VALIDATION_ERROR,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  PagedPaymentsResponse listPayments(
      @Parameter(description = "Optional payment status filter") @RequestParam(required = false)
          PaymentStatus status,
      @Parameter(description = "Optional biller code filter", example = "ELECTROCO")
          @RequestParam(required = false)
          String billerCode,
      @Parameter(
              description =
                  "Optional substring search matching paymentReference or customerIdentifier")
          @RequestParam(required = false)
          String query,
      @Parameter(description = "Zero-based page index", example = "0")
          @RequestParam(defaultValue = "0")
          int page,
      @Parameter(description = "Page size (1..100)", example = "20")
          @RequestParam(defaultValue = "20")
          int size) {
    if (page < 0) {
      throw new IllegalArgumentException("page must be non-negative");
    }
    if (size < 1 || size > 100) {
      throw new IllegalArgumentException("size must be between 1 and 100");
    }
    UUID scopeActorId =
        (actorProvider.hasRole("SUPPORT") || actorProvider.hasRole("ADMIN"))
            ? null
            : actorProvider.requireActorId();
    Page<PaymentSummary> result =
        queryService.searchPayments(
            scopeActorId, status, billerCode, query, PageRequest.of(page, size));
    return new PagedPaymentsResponse(
        result.getContent(),
        result.getNumber(),
        result.getSize(),
        result.getTotalElements(),
        result.getTotalPages());
  }

  @GetMapping("/{reference}")
  @Operation(
      summary = "Lookup payment by reference",
      description =
          "Returns current payment status, biller transaction ID, full transition history, and"
              + " associated ledger entries.")
  @ApiResponse(responseCode = "200", description = "Payment details retrieved")
  @ApiResponse(
      responseCode = "403",
      description = DESC_FORBIDDEN,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = DESC_PAYMENT_NOT_FOUND,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  PaymentView getByReference(
      @Parameter(description = "Unique payment reference", example = "LL-20261217-0001")
          @PathVariable
          String reference) {
    PaymentView view = queryService.getPaymentView(reference);
    actorProvider.requireActorOrRole(view.payerUserId(), "SUPPORT", "ADMIN");
    return view;
  }

  @PostMapping("/{reference}/refund-requests")
  @Operation(
      summary = "Request post-completion refund",
      description =
          "Allows the payer of a COMPLETED payment to submit a refund request for support review.")
  @ApiResponse(responseCode = "200", description = "Refund request recorded")
  @ApiResponse(
      responseCode = "400",
      description = DESC_VALIDATION_ERROR,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "403",
      description = DESC_FORBIDDEN,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = DESC_PAYMENT_NOT_FOUND,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "409",
      description = DESC_TRANSITION_CONFLICT,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  PaymentView requestRefund(
      @Parameter(description = "Unique payment reference", example = "LL-20261217-0001")
          @PathVariable
          String reference,
      @Valid @RequestBody RefundReasonRequest request) {
    PaymentView existing = queryService.getPaymentView(reference);
    executionService.requestRefund(existing.id(), request.reason());
    return queryService.getPaymentView(reference);
  }

  @PostMapping("/{reference}/refund-approve")
  @Operation(
      summary = "Approve pending refund (support)",
      description =
          "Support action approving a REFUND_REQUESTED payment, crediting the payer wallet, and"
              + " reversing fee/commission postings.")
  @ApiResponse(responseCode = "200", description = "Refund approved and posted")
  @ApiResponse(
      responseCode = "400",
      description = DESC_VALIDATION_ERROR,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "403",
      description = DESC_FORBIDDEN,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = DESC_PAYMENT_NOT_FOUND,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "409",
      description = DESC_TRANSITION_CONFLICT,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  PaymentView approveRefund(
      @Parameter(description = "Unique payment reference", example = "LL-20261217-0001")
          @PathVariable
          String reference,
      @Valid @RequestBody RefundReasonRequest request) {
    PaymentView existing = queryService.getPaymentView(reference);
    executionService.refundCompleted(existing.id(), request.reason());
    return queryService.getPaymentView(reference);
  }

  @PostMapping("/{reference}/refund-reject")
  @Operation(
      summary = "Reject pending refund (support)",
      description =
          "Support action rejecting a REFUND_REQUESTED payment and returning it to COMPLETED.")
  @ApiResponse(responseCode = "200", description = "Refund request rejected")
  @ApiResponse(
      responseCode = "400",
      description = DESC_VALIDATION_ERROR,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "403",
      description = DESC_FORBIDDEN,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = DESC_PAYMENT_NOT_FOUND,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "409",
      description = DESC_TRANSITION_CONFLICT,
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  PaymentView rejectRefund(
      @Parameter(description = "Unique payment reference", example = "LL-20261217-0001")
          @PathVariable
          String reference,
      @Valid @RequestBody RefundReasonRequest request) {
    PaymentView existing = queryService.getPaymentView(reference);
    executionService.rejectRefundRequest(existing.id(), request.reason());
    return queryService.getPaymentView(reference);
  }

  private static HttpStatus resolveStatus(PaymentView view) {
    if (view.status() == PaymentStatus.REJECTED) {
      return HttpStatus.UNPROCESSABLE_CONTENT;
    }
    if (view.duplicate()) {
      return HttpStatus.OK;
    }
    if (view.status() == PaymentStatus.COMPLETED) {
      return HttpStatus.CREATED;
    }
    if (view.status() == PaymentStatus.SENT_TO_BILLER || view.status() == PaymentStatus.UNKNOWN) {
      return HttpStatus.ACCEPTED;
    }
    return HttpStatus.OK;
  }
}
