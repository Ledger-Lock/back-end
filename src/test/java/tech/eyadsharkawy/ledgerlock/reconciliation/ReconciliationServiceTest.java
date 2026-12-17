package tech.eyadsharkawy.ledgerlock.reconciliation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tech.eyadsharkawy.ledgerlock.audit.AuditService;
import tech.eyadsharkawy.ledgerlock.catalog.BillerCatalogService;
import tech.eyadsharkawy.ledgerlock.catalog.BillerProtocol;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.BillerDto;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.ReconciliationPaymentRecord;
import tech.eyadsharkawy.ledgerlock.payment.PaymentQueryService;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;
import tech.eyadsharkawy.ledgerlock.reconciliation.ReconciliationDtos.ReconciliationDiscrepancy;
import tech.eyadsharkawy.ledgerlock.reconciliation.ReconciliationDtos.ReconciliationReportView;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;

class ReconciliationServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-17T23:00:00Z");
  private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  @AfterEach
  void clearAuth() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void detectsMatchedRowsAndAllFourDiscrepancyTypesAndAuditsReport() {
    BillerCatalogService catalogService = mock(BillerCatalogService.class);
    PaymentQueryService paymentQueryService = mock(PaymentQueryService.class);
    ReconciliationReportRepository repository = mock(ReconciliationReportRepository.class);
    AuditService auditService = mock(AuditService.class);

    ReconciliationService service =
        new ReconciliationService(
            catalogService,
            paymentQueryService,
            repository,
            auditService,
            new SecurityActorProvider(),
            "Africa/Cairo",
            FIXED_CLOCK);

    UUID supportId = UUID.randomUUID();
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                supportId.toString(), "test", List.of(() -> "ROLE_SUPPORT")));

    UUID billerId = UUID.randomUUID();
    when(catalogService.get("electroco"))
        .thenReturn(
            new BillerDto(
                billerId, "ELECTROCO", "ElectroCo", BillerProtocol.REST_JSON, true, List.of()));

    ReconciliationPaymentRecord matched =
        paymentRecord("LL-MATCH", "100.00", PaymentStatus.COMPLETED, "ELC-1");
    ReconciliationPaymentRecord statusMismatch =
        paymentRecord("LL-STATUS", "50.00", PaymentStatus.FAILED, null);
    ReconciliationPaymentRecord amountMismatch =
        paymentRecord("LL-AMOUNT", "75.00", PaymentStatus.COMPLETED, "ELC-3");
    ReconciliationPaymentRecord missingInFile =
        paymentRecord("LL-MISSING-FILE", "30.00", PaymentStatus.COMPLETED, "ELC-4");

    when(paymentQueryService.findPaymentsForBillerInRange(eq("ELECTROCO"), any(), any()))
        .thenReturn(List.of(matched, statusMismatch, amountMismatch, missingInFile));
    when(paymentQueryService.findPaymentsByReferences(any()))
        .thenReturn(List.of(matched, statusMismatch, amountMismatch));
    when(repository.save(any(ReconciliationReportEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    String csv =
        """
        reference,amount,status,billerTransactionId
        LL-MATCH,100.00,SETTLED,ELC-1
        LL-STATUS,50.00,SETTLED,ELC-2
        LL-AMOUNT,80.00,SETTLED,ELC-3
        LL-GHOST,25.00,SETTLED,ELC-9
        """;

    ReconciliationReportView report =
        service.reconcile("electroco", LocalDate.of(2026, 12, 17), csv);

    assertEquals("ELECTROCO", report.billerCode());
    assertEquals(4, report.totalBillerRecords());
    assertEquals(1, report.matchedCount());
    assertEquals(4, report.discrepancyCount());
    assertEquals(
        List.of(
            DiscrepancyType.STATUS_MISMATCH,
            DiscrepancyType.AMOUNT_MISMATCH,
            DiscrepancyType.MISSING_IN_LEDGERLOCK,
            DiscrepancyType.MISSING_IN_BILLER_FILE),
        report.discrepancies().stream().map(ReconciliationDiscrepancy::type).toList());

    verify(auditService)
        .log(
            eq("RECONCILIATION_COMPLETED"),
            eq("RECONCILIATION_REPORT"),
            eq(report.id().toString()),
            anyString());
  }

  private static ReconciliationPaymentRecord paymentRecord(
      String ref, String amount, PaymentStatus status, String billerTx) {
    return new ReconciliationPaymentRecord(
        UUID.randomUUID(),
        ref,
        "ELECTROCO",
        new BigDecimal(amount),
        new BigDecimal(amount).add(new BigDecimal("2.50")),
        status,
        billerTx,
        NOW.minusSeconds(1800));
  }
}
