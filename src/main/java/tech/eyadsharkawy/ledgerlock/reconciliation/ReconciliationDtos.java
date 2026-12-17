package tech.eyadsharkawy.ledgerlock.reconciliation;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Public DTOs exposed by the reconciliation module. */
public final class ReconciliationDtos {

  private ReconciliationDtos() {}

  /** Single discrepancy detected between a biller settlement file and LedgerLock records. */
  @Schema(description = "Single settlement discrepancy flagged for support review.")
  public record ReconciliationDiscrepancy(
      @Schema(description = "LedgerLock payment reference", example = "LL-20261217-0001")
          String paymentReference,
      @Schema(description = "Classification of the mismatch") DiscrepancyType type,
      @Schema(description = "Amount reported by LedgerLock (null when missing)")
          BigDecimal ledgerLockAmount,
      @Schema(description = "Amount reported in biller CSV (null when missing)")
          BigDecimal billerAmount,
      @Schema(description = "Payment status in LedgerLock") String ledgerLockStatus,
      @Schema(description = "Settlement status in biller CSV") String billerStatus,
      @Schema(description = "Human-readable explanation") String detail) {}

  /** Summary and itemized discrepancies of a persisted reconciliation run. */
  @Schema(description = "Persisted biller settlement reconciliation report.")
  public record ReconciliationReportView(
      @Schema(description = "Report UUID") UUID id,
      @Schema(description = "Biller UUID") UUID billerId,
      @Schema(description = "Biller code", example = "ELECTROCO") String billerCode,
      @Schema(description = "Accounting settlement date", example = "2026-12-17")
          LocalDate settlementDate,
      @Schema(description = "Total rows present in biller CSV") int totalBillerRecords,
      @Schema(description = "Number of matching rows") int matchedCount,
      @Schema(description = "Number of flagged discrepancies") int discrepancyCount,
      @Schema(description = "Detailed discrepancy items")
          List<ReconciliationDiscrepancy> discrepancies,
      @Schema(description = "UTC timestamp when reconciliation completed") Instant createdAt) {}
}
