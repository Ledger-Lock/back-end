package tech.eyadsharkawy.ledgerlock.integration;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryRequest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.InquiryResult;
import tech.eyadsharkawy.ledgerlock.integration.netco.NetCoBatchService;
import tech.eyadsharkawy.ledgerlock.integration.netco.NetCoBatchService.BatchFileInfo;
import tech.eyadsharkawy.ledgerlock.integration.netco.NetCoBatchService.NetCoItemView;
import tech.eyadsharkawy.ledgerlock.integration.netco.NetCoBatchService.ResultSummary;
import tech.eyadsharkawy.ledgerlock.integration.netco.NetCoItemStatus;
import tech.eyadsharkawy.ledgerlock.integration.topupnet.TopUpNetCallback;
import tech.eyadsharkawy.ledgerlock.integration.topupnet.TopUpNetCallbackService;

@RestController
@RequestMapping("/api/v1")
@Tag(
    name = "Biller Integration",
    description =
        "Execute bill inquiries, submit biller payments, receive async callbacks, and manage NetCo"
            + " CSV batches.")
class BillerApiController {

  private static final String MEDIA_PROBLEM_JSON = "application/problem+json";
  private static final String DESC_BILLER_OR_SERVICE_NOT_FOUND = "Biller or service not found";
  private static final String DESC_BILLER_UNAVAILABLE = "Upstream biller communication error";
  private static final String DESC_BILLER_TIMEOUT = "Upstream biller request timed out";

  private final BillerIntegrationService integration;
  private final TopUpNetCallbackService callbacks;
  private final NetCoBatchService netco;

  BillerApiController(
      BillerIntegrationService integration,
      TopUpNetCallbackService callbacks,
      NetCoBatchService netco) {
    this.integration = integration;
    this.callbacks = callbacks;
    this.netco = netco;
  }

  @PostMapping("/inquiries")
  @Operation(
      summary = "Inquire bill balance",
      description =
          "Validates caller fields against the catalog and queries the upstream biller for the"
              + " current amount due.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Bill inquiry succeeded"),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid inquiry request or field validation failure",
        content =
            @Content(
                mediaType = MEDIA_PROBLEM_JSON,
                schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(
        responseCode = "404",
        description = DESC_BILLER_OR_SERVICE_NOT_FOUND,
        content =
            @Content(
                mediaType = MEDIA_PROBLEM_JSON,
                schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(
        responseCode = "422",
        description = "Inquiry not supported by biller or rejected upstream",
        content =
            @Content(
                mediaType = MEDIA_PROBLEM_JSON,
                schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(
        responseCode = "502",
        description = DESC_BILLER_UNAVAILABLE,
        content =
            @Content(
                mediaType = MEDIA_PROBLEM_JSON,
                schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(
        responseCode = "504",
        description = DESC_BILLER_TIMEOUT,
        content =
            @Content(
                mediaType = MEDIA_PROBLEM_JSON,
                schema = @Schema(implementation = ProblemDetail.class)))
  })
  InquiryResult inquire(@Valid @RequestBody InquiryRequest request) {
    return integration.inquire(request);
  }

  @PostMapping("/biller-payments")
  @Operation(
      summary = "Submit biller payment",
      description =
          "Validates inputs and amount bounds, then dispatches the payment to the target biller"
              + " adapter.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Payment dispatched to biller"),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid payment request, amount out of range, or field validation failure",
        content =
            @Content(
                mediaType = MEDIA_PROBLEM_JSON,
                schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(
        responseCode = "404",
        description = DESC_BILLER_OR_SERVICE_NOT_FOUND,
        content =
            @Content(
                mediaType = MEDIA_PROBLEM_JSON,
                schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(
        responseCode = "422",
        description = "Payment rejected by biller",
        content =
            @Content(
                mediaType = MEDIA_PROBLEM_JSON,
                schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(
        responseCode = "502",
        description = DESC_BILLER_UNAVAILABLE,
        content =
            @Content(
                mediaType = MEDIA_PROBLEM_JSON,
                schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(
        responseCode = "504",
        description = DESC_BILLER_TIMEOUT,
        content =
            @Content(
                mediaType = MEDIA_PROBLEM_JSON,
                schema = @Schema(implementation = ProblemDetail.class)))
  })
  BillerPaymentResult pay(@Valid @RequestBody BillerPaymentRequest request) {
    return integration.pay(request);
  }

  @GetMapping("/biller-payments/{reference}")
  @Operation(
      summary = "Query biller payment status",
      description = "Queries the upstream biller adapter for the latest status of a payment.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Payment status retrieved"),
    @ApiResponse(
        responseCode = "404",
        description = "Biller or payment reference not found",
        content =
            @Content(
                mediaType = MEDIA_PROBLEM_JSON,
                schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(
        responseCode = "502",
        description = DESC_BILLER_UNAVAILABLE,
        content =
            @Content(
                mediaType = MEDIA_PROBLEM_JSON,
                schema = @Schema(implementation = ProblemDetail.class))),
    @ApiResponse(
        responseCode = "504",
        description = DESC_BILLER_TIMEOUT,
        content =
            @Content(
                mediaType = MEDIA_PROBLEM_JSON,
                schema = @Schema(implementation = ProblemDetail.class)))
  })
  BillerPaymentResult status(
      @Parameter(description = "LedgerLock payment reference", example = "LL-20261217-0001")
          @PathVariable
          String reference,
      @Parameter(description = "Biller code handling the payment", example = "ELECTROCO")
          @RequestParam
          String billerCode) {
    return integration.queryStatus(billerCode, reference);
  }

  @PostMapping("/callbacks/topupnet")
  @Operation(
      summary = "Receive TopUpNet callback",
      description =
          "Idempotently processes an asynchronous completion or failure webhook sent by TopUpNet.")
  @ApiResponses({
    @ApiResponse(responseCode = "200", description = "Callback processed or deduplicated"),
    @ApiResponse(
        responseCode = "400",
        description = "Invalid callback payload",
        content =
            @Content(
                mediaType = MEDIA_PROBLEM_JSON,
                schema = @Schema(implementation = ProblemDetail.class)))
  })
  Map<String, String> topUpCallback(@Valid @RequestBody TopUpNetCallback callback) {
    return Map.of("outcome", callbacks.handle(callback).name());
  }

  @PostMapping("/netco/batches")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Generate NetCo batch CSV",
      description = "Exports all currently queued NetCo internet payments into a batch CSV file.")
  @ApiResponse(responseCode = "201", description = "NetCo batch CSV generated")
  BatchFileInfo generateNetCoBatch() {
    return netco.generateBatchFile();
  }

  @PostMapping(value = "/netco/results", consumes = "text/csv")
  @Operation(
      summary = "Ingest NetCo settlement results",
      description = "Parses a NetCo CSV settlement result file and updates queued batch items.")
  @ApiResponse(responseCode = "200", description = "NetCo result CSV processed")
  ResultSummary netCoResults(
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              description = "Raw NetCo settlement result CSV payload",
              required = true,
              content =
                  @Content(
                      mediaType = "text/csv",
                      schema =
                          @Schema(
                              type = "string",
                              example = "reference,status,errorCode\nLL-001,PAID,")))
          @RequestBody
          String csv) {
    return netco.processResultFile(csv);
  }

  @GetMapping("/netco/items")
  @Operation(
      summary = "List NetCo batch items",
      description = "Lists NetCo batch items, optionally filtered by item processing status.")
  @ApiResponse(responseCode = "200", description = "NetCo batch items retrieved")
  List<NetCoItemView> netCoItems(
      @Parameter(description = "Optional status filter (QUEUED, SENT, PAID, FAILED)")
          @RequestParam(required = false)
          NetCoItemStatus status) {
    return netco.listViews(status);
  }
}
