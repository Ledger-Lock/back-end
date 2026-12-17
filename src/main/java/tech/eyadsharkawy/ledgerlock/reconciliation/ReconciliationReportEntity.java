package tech.eyadsharkawy.ledgerlock.reconciliation;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tech.eyadsharkawy.ledgerlock.reconciliation.ReconciliationDtos.ReconciliationDiscrepancy;
import tech.eyadsharkawy.ledgerlock.reconciliation.ReconciliationDtos.ReconciliationReportView;

@Entity
@Table(name = "reconciliation_reports")
class ReconciliationReportEntity {

  @Id private UUID id;

  @Column(name = "biller_id", nullable = false, updatable = false)
  private UUID billerId;

  @Column(name = "biller_code", nullable = false, updatable = false, length = 32)
  private String billerCode;

  @Column(name = "settlement_date", nullable = false, updatable = false)
  private LocalDate settlementDate;

  @Column(name = "total_biller_records", nullable = false, updatable = false)
  private int totalBillerRecords;

  @Column(name = "matched_count", nullable = false, updatable = false)
  private int matchedCount;

  @Column(name = "discrepancy_count", nullable = false, updatable = false)
  private int discrepancyCount;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "discrepancies", nullable = false, columnDefinition = "jsonb")
  private List<ReconciliationDiscrepancy> discrepancies;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected ReconciliationReportEntity() {}

  static ReconciliationReportEntity create(
      UUID billerId,
      String billerCode,
      LocalDate settlementDate,
      int totalBillerRecords,
      int matchedCount,
      List<ReconciliationDiscrepancy> discrepancies,
      Instant now) {
    ReconciliationReportEntity entity = new ReconciliationReportEntity();
    entity.id = UUID.randomUUID();
    entity.billerId = billerId;
    entity.billerCode = billerCode;
    entity.settlementDate = settlementDate;
    entity.totalBillerRecords = totalBillerRecords;
    entity.matchedCount = matchedCount;
    entity.discrepancies = List.copyOf(discrepancies);
    entity.discrepancyCount = entity.discrepancies.size();
    entity.createdAt = now.truncatedTo(ChronoUnit.MICROS);
    return entity;
  }

  UUID id() {
    return id;
  }

  ReconciliationReportView toView() {
    return new ReconciliationReportView(
        id,
        billerId,
        billerCode,
        settlementDate,
        totalBillerRecords,
        matchedCount,
        discrepancyCount,
        List.copyOf(discrepancies),
        createdAt);
  }
}
