package tech.eyadsharkawy.ledgerlock.reconciliation;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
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
import tech.eyadsharkawy.ledgerlock.reconciliation.ReconciliationDtos.ReconciliationReportView;

@RestController
@RequestMapping("/api/v1/reconciliation/reports")
@Tag(
    name = "Reconciliation",
    description = "Upload nightly biller settlement CSVs and inspect discrepancy reports.")
class ReconciliationController {

  private static final String MEDIA_PROBLEM_JSON = "application/problem+json";

  private final ReconciliationService service;

  ReconciliationController(ReconciliationService service) {
    this.service = service;
  }

  @PostMapping(consumes = "text/csv")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Run biller settlement reconciliation",
      description =
          "Parses a biller CSV settlement file, compares it with LedgerLock payments, and"
              + " persists a discrepancy report.")
  @ApiResponse(responseCode = "201", description = "Reconciliation report created")
  @ApiResponse(
      responseCode = "400",
      description = "Malformed settlement CSV or invalid query parameters",
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "403",
      description = "SUPPORT or ADMIN role required",
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "Biller not found",
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  ReconciliationReportView reconcile(
      @Parameter(description = "Target biller code", example = "ELECTROCO") @RequestParam
          String billerCode,
      @Parameter(description = "Accounting settlement date (YYYY-MM-DD)", example = "2026-12-17")
          @RequestParam
          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate settlementDate,
      @io.swagger.v3.oas.annotations.parameters.RequestBody(
              description = "Biller settlement CSV payload",
              required = true,
              content =
                  @Content(
                      mediaType = "text/csv",
                      schema =
                          @Schema(
                              type = "string",
                              example =
                                  "reference,amount,status,billerTransactionId\n"
                                      + "LL-001,100.00,SETTLED,ELC-1")))
          @RequestBody
          String csvContent) {
    return service.reconcile(billerCode, settlementDate, csvContent);
  }

  @GetMapping
  @Operation(
      summary = "List reconciliation reports",
      description = "Lists persisted reconciliation reports with optional biller and date filters.")
  @ApiResponse(responseCode = "200", description = "Reconciliation reports retrieved")
  @ApiResponse(
      responseCode = "403",
      description = "SUPPORT or ADMIN role required",
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  List<ReconciliationReportView> list(
      @Parameter(description = "Optional biller code filter", example = "ELECTROCO")
          @RequestParam(required = false)
          String billerCode,
      @Parameter(
              description = "Optional settlement date filter (YYYY-MM-DD)",
              example = "2026-12-17")
          @RequestParam(required = false)
          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate settlementDate) {
    return service.listReports(billerCode, settlementDate);
  }

  @GetMapping("/{id}")
  @Operation(
      summary = "Get reconciliation report",
      description = "Returns a single persisted reconciliation report and its discrepancies.")
  @ApiResponse(responseCode = "200", description = "Reconciliation report retrieved")
  @ApiResponse(
      responseCode = "403",
      description = "SUPPORT or ADMIN role required",
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "Reconciliation report not found",
      content =
          @Content(
              mediaType = MEDIA_PROBLEM_JSON,
              schema = @Schema(implementation = ProblemDetail.class)))
  ReconciliationReportView get(
      @Parameter(description = "Reconciliation report UUID") @PathVariable UUID id) {
    return service.getReport(id);
  }
}
