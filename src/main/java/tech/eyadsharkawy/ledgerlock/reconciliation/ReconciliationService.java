package tech.eyadsharkawy.ledgerlock.reconciliation;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.eyadsharkawy.ledgerlock.audit.AuditService;
import tech.eyadsharkawy.ledgerlock.catalog.BillerCatalogService;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.BillerDto;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.ReconciliationPaymentRecord;
import tech.eyadsharkawy.ledgerlock.payment.PaymentQueryService;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;
import tech.eyadsharkawy.ledgerlock.reconciliation.ReconciliationDtos.ReconciliationDiscrepancy;
import tech.eyadsharkawy.ledgerlock.reconciliation.ReconciliationDtos.ReconciliationReportView;
import tech.eyadsharkawy.ledgerlock.reconciliation.SettlementCsvParser.SettlementRow;
import tech.eyadsharkawy.ledgerlock.reconciliation.SettlementCsvParser.SettlementRow.BillerSettlementStatus;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;

/** Reconciles daily biller CSV settlement files against LedgerLock payment records. */
@Service
public class ReconciliationService {

  private final BillerCatalogService billerCatalogService;
  private final PaymentQueryService paymentQueryService;
  private final ReconciliationReportRepository repository;
  private final AuditService auditService;
  private final SecurityActorProvider actorProvider;
  private final ZoneId accountingZone;
  private final Clock clock;

  ReconciliationService(
      BillerCatalogService billerCatalogService,
      PaymentQueryService paymentQueryService,
      ReconciliationReportRepository repository,
      AuditService auditService,
      SecurityActorProvider actorProvider,
      @Value("${ledgerlock.fraud.accounting-zone:Africa/Cairo}") String accountingZoneId,
      Clock clock) {
    this.billerCatalogService = billerCatalogService;
    this.paymentQueryService = paymentQueryService;
    this.repository = repository;
    this.auditService = auditService;
    this.actorProvider = actorProvider;
    this.accountingZone = ZoneId.of(accountingZoneId);
    this.clock = clock;
  }

  /**
   * Parses a biller CSV file, compares against LedgerLock records, and persists an audit report.
   */
  @Transactional
  public ReconciliationReportView reconcile(
      String billerCode, LocalDate settlementDate, String csvContent) {
    actorProvider.requireActorOrRole(SecurityActorProvider.SYSTEM_ACTOR_ID, "SUPPORT", "ADMIN");
    Objects.requireNonNull(settlementDate, "settlementDate must not be null");
    BillerDto biller = billerCatalogService.get(billerCode);
    List<SettlementRow> csvRows = SettlementCsvParser.parse(csvContent);

    Instant startInclusive = settlementDate.atStartOfDay(accountingZone).toInstant();
    Instant endExclusive = settlementDate.plusDays(1).atStartOfDay(accountingZone).toInstant();

    List<ReconciliationPaymentRecord> dayPayments =
        paymentQueryService.findPaymentsForBillerInRange(
            biller.code(), startInclusive, endExclusive);
    List<String> csvRefs = csvRows.stream().map(SettlementRow::reference).distinct().toList();
    List<ReconciliationPaymentRecord> refPayments =
        paymentQueryService.findPaymentsByReferences(csvRefs);

    Map<String, ReconciliationPaymentRecord> byReference = new HashMap<>();
    dayPayments.forEach(payment -> byReference.putIfAbsent(payment.paymentReference(), payment));
    refPayments.forEach(payment -> byReference.putIfAbsent(payment.paymentReference(), payment));

    List<ReconciliationDiscrepancy> discrepancies = new ArrayList<>();
    Set<String> seenCsvRefs = new HashSet<>();
    int matched = 0;

    for (SettlementRow row : csvRows) {
      seenCsvRefs.add(row.reference());
      ReconciliationPaymentRecord payment = byReference.get(row.reference());
      if (payment == null) {
        discrepancies.add(
            new ReconciliationDiscrepancy(
                row.reference(),
                DiscrepancyType.MISSING_IN_LEDGERLOCK,
                null,
                row.amount(),
                null,
                row.status().name(),
                "Reference exists in biller settlement file but not in LedgerLock"));
      } else {
        ReconciliationDiscrepancy mismatch = compareRow(biller.code(), row, payment);
        if (mismatch == null) {
          matched++;
        } else {
          discrepancies.add(mismatch);
        }
      }
    }

    for (ReconciliationPaymentRecord dayRecord : dayPayments) {
      if (dayRecord.status() == PaymentStatus.COMPLETED
          && !seenCsvRefs.contains(dayRecord.paymentReference())) {
        discrepancies.add(
            new ReconciliationDiscrepancy(
                dayRecord.paymentReference(),
                DiscrepancyType.MISSING_IN_BILLER_FILE,
                dayRecord.billAmount(),
                null,
                dayRecord.status().name(),
                null,
                "Completed payment in LedgerLock is missing from biller settlement file"));
      }
    }

    ReconciliationReportEntity saved =
        repository.save(
            ReconciliationReportEntity.create(
                biller.id(),
                biller.code(),
                settlementDate,
                csvRows.size(),
                matched,
                discrepancies,
                Instant.now(clock)));

    auditService.log(
        "RECONCILIATION_COMPLETED",
        "RECONCILIATION_REPORT",
        saved.id().toString(),
        "Reconciled "
            + biller.code()
            + " for "
            + settlementDate
            + " (matched="
            + matched
            + ", discrepancies="
            + discrepancies.size()
            + ")");
    return saved.toView();
  }

  /** Lists persisted reconciliation reports, optionally filtered by biller code and date. */
  @Transactional(readOnly = true)
  public List<ReconciliationReportView> listReports(String billerCode, LocalDate settlementDate) {
    List<ReconciliationReportEntity> entities;
    if (billerCode != null && !billerCode.isBlank()) {
      String normalized = billerCode.trim().toUpperCase(Locale.ROOT);
      entities =
          settlementDate == null
              ? repository.findByBillerCodeOrderByCreatedAtDesc(normalized)
              : repository.findByBillerCodeAndSettlementDateOrderByCreatedAtDesc(
                  normalized, settlementDate);
    } else {
      entities = repository.findAllByOrderByCreatedAtDesc();
    }
    return entities.stream().map(ReconciliationReportEntity::toView).toList();
  }

  /** Returns one reconciliation report by ID. */
  @Transactional(readOnly = true)
  public ReconciliationReportView getReport(UUID id) {
    Objects.requireNonNull(id, "id must not be null");
    return repository
        .findById(id)
        .orElseThrow(() -> new NoSuchElementException("Reconciliation report not found: " + id))
        .toView();
  }

  private static ReconciliationDiscrepancy compareRow(
      String billerCode, SettlementRow row, ReconciliationPaymentRecord payment) {
    if (!billerCode.equalsIgnoreCase(payment.billerCode())) {
      return new ReconciliationDiscrepancy(
          row.reference(),
          DiscrepancyType.STATUS_MISMATCH,
          payment.billAmount(),
          row.amount(),
          payment.status().name(),
          row.status().name(),
          "Payment belongs to biller " + payment.billerCode() + " instead of " + billerCode);
    }
    boolean statusMatches = statusMatches(row.status(), payment.status());
    if (!statusMatches) {
      return new ReconciliationDiscrepancy(
          row.reference(),
          DiscrepancyType.STATUS_MISMATCH,
          payment.billAmount(),
          row.amount(),
          payment.status().name(),
          row.status().name(),
          "Biller reported " + row.status() + " while LedgerLock recorded " + payment.status());
    }
    if (payment.billAmount().compareTo(row.amount()) != 0) {
      return new ReconciliationDiscrepancy(
          row.reference(),
          DiscrepancyType.AMOUNT_MISMATCH,
          payment.billAmount(),
          row.amount(),
          payment.status().name(),
          row.status().name(),
          "Amount differs between LedgerLock and biller settlement file");
    }
    return null;
  }

  private static boolean statusMatches(
      BillerSettlementStatus billerStatus, PaymentStatus ledgerLockStatus) {
    if (billerStatus == BillerSettlementStatus.SETTLED) {
      return ledgerLockStatus == PaymentStatus.COMPLETED;
    }
    return ledgerLockStatus == PaymentStatus.FAILED
        || ledgerLockStatus == PaymentStatus.REFUNDED
        || ledgerLockStatus == PaymentStatus.REJECTED;
  }
}
