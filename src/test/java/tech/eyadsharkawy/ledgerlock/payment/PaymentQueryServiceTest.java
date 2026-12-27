package tech.eyadsharkawy.ledgerlock.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import tech.eyadsharkawy.ledgerlock.accounts.AccountsService;
import tech.eyadsharkawy.ledgerlock.accounts.domain.LedgerEntry;
import tech.eyadsharkawy.ledgerlock.accounts.domain.LedgerEntryType;
import tech.eyadsharkawy.ledgerlock.fees.ServiceCategory;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentSummary;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentView;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.ReconciliationPaymentRecord;
import tech.eyadsharkawy.ledgerlock.payment.domain.Payment;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentAmounts;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;

class PaymentQueryServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-17T11:00:00Z");
  private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  @Test
  void returnsFullPaymentViewWithHistoryAndLedgerEntries() {
    PaymentRepository paymentRepository = mock(PaymentRepository.class);
    PaymentIntentRepository intentRepository = mock(PaymentIntentRepository.class);
    AccountsService accountsService = mock(AccountsService.class);
    PaymentQueryServiceImpl queryService =
        new PaymentQueryServiceImpl(
            paymentRepository, intentRepository, accountsService, FIXED_CLOCK);

    UUID payerId = UUID.randomUUID();
    UUID initiatorId = UUID.randomUUID();
    UUID walletId = UUID.randomUUID();
    Payment payment =
        new Payment(
            UUID.randomUUID(),
            "LL-QUERY-1",
            "idem-q1",
            new PaymentAmounts(new BigDecimal("100.00"), new BigDecimal("2.50"), BigDecimal.ZERO),
            FIXED_CLOCK);
    payment.transitionTo(PaymentStatus.FUNDS_HELD, "Hold placed");
    payment.transitionTo(PaymentStatus.SENT_TO_BILLER, "Sent");
    payment.assignBillerTransactionId("ELC-77");
    payment.transitionTo(PaymentStatus.COMPLETED, "Confirmed");

    PaymentEntity entity = PaymentEntity.from(payment, FIXED_CLOCK);
    entity.assignExecutionMetadata(payerId, initiatorId, UUID.randomUUID(), "12345678");

    PaymentIntentEntity intent =
        PaymentIntentEntity.create(
            new PaymentRequest(
                "LL-QUERY-1",
                "idem-q1",
                payerId,
                initiatorId,
                "ELECTROCO",
                ServiceCategory.ELECTRICITY,
                new BigDecimal("100.00"),
                "12345678"),
            payment.id(),
            NOW);

    LedgerEntry holdEntry =
        new LedgerEntry(
            UUID.randomUUID(),
            walletId,
            null,
            LedgerEntryType.HOLD,
            new BigDecimal("102.50"),
            "LL-QUERY-1",
            "Reserve funds",
            new BigDecimal("97.50"),
            new BigDecimal("102.50"),
            NOW);

    when(paymentRepository.findByPaymentReference("LL-QUERY-1")).thenReturn(Optional.of(entity));
    when(intentRepository.findByPaymentId(payment.id())).thenReturn(Optional.of(intent));
    when(accountsService.getEntriesForPaymentReference("LL-QUERY-1"))
        .thenReturn(List.of(holdEntry));

    PaymentView view = queryService.getPaymentView("LL-QUERY-1");

    assertEquals("LL-QUERY-1", view.paymentReference());
    assertEquals("ELECTROCO", view.billerCode());
    assertEquals(PaymentStatus.COMPLETED, view.status());
    assertEquals("ELC-77", view.billerTransactionId());
    assertEquals(3, view.stateHistory().size());
    assertEquals(1, view.ledgerEntries().size());
    assertEquals("HOLD", view.ledgerEntries().getFirst().entryType());
  }

  @Test
  void queriesReconciliationRecordsByBillerAndReferences() {
    PaymentRepository paymentRepository = mock(PaymentRepository.class);
    PaymentIntentRepository intentRepository = mock(PaymentIntentRepository.class);
    AccountsService accountsService = mock(AccountsService.class);
    PaymentQueryServiceImpl queryService =
        new PaymentQueryServiceImpl(
            paymentRepository, intentRepository, accountsService, FIXED_CLOCK);

    Payment payment =
        new Payment(
            UUID.randomUUID(),
            "LL-REC-1",
            "idem-r1",
            new PaymentAmounts(new BigDecimal("200.00"), new BigDecimal("2.50"), BigDecimal.ZERO),
            FIXED_CLOCK);
    payment.transitionTo(PaymentStatus.FUNDS_HELD, "Hold");
    payment.transitionTo(PaymentStatus.SENT_TO_BILLER, "Sent");
    payment.assignBillerTransactionId("ELC-88");
    payment.transitionTo(PaymentStatus.COMPLETED, "Confirmed");
    PaymentEntity entity = PaymentEntity.from(payment, FIXED_CLOCK);

    UUID payerId = UUID.randomUUID();
    PaymentIntentEntity intent =
        PaymentIntentEntity.create(
            new PaymentRequest(
                "LL-REC-1",
                "idem-r1",
                payerId,
                payerId,
                "ELECTROCO",
                ServiceCategory.ELECTRICITY,
                new BigDecimal("200.00"),
                "12345678"),
            payment.id(),
            NOW);

    Instant start = NOW.minusSeconds(3600);
    Instant end = NOW.plusSeconds(3600);
    when(paymentRepository.findByBillerCodeAndCreatedAtBetween("ELECTROCO", start, end))
        .thenReturn(List.of(entity));
    when(intentRepository.findByPaymentIdIn(List.of(payment.id()))).thenReturn(List.of(intent));

    List<ReconciliationPaymentRecord> records =
        queryService.findPaymentsForBillerInRange("electroco", start, end);
    assertEquals(1, records.size());
    assertEquals("ELECTROCO", records.getFirst().billerCode());
    assertEquals("ELC-88", records.getFirst().billerTransactionId());

    assertEquals(List.of(), queryService.findPaymentsByReferences(List.of()));
    verify(paymentRepository, never()).findByPaymentReferenceIn(any());

    when(paymentRepository.findByPaymentReference("MISSING")).thenReturn(Optional.empty());
    assertThrows(NoSuchElementException.class, () -> queryService.getPaymentView("MISSING"));
    verify(accountsService, never()).getEntriesForPaymentReference(anyString());
  }

  @Test
  void resolvesMatchingPayerIdsWhenSearchingPaymentsByQuery() {
    PaymentRepository paymentRepository = mock(PaymentRepository.class);
    PaymentIntentRepository intentRepository = mock(PaymentIntentRepository.class);
    AccountsService accountsService = mock(AccountsService.class);
    PaymentQueryServiceImpl queryService =
        new PaymentQueryServiceImpl(
            paymentRepository, intentRepository, accountsService, FIXED_CLOCK);

    UUID payerId = UUID.randomUUID();
    PageRequest pageable = PageRequest.of(0, 10);
    when(accountsService.findAccountIdsMatching("nadia")).thenReturn(List.of(payerId));
    when(paymentRepository.searchPayments(
            null, null, "", "nadia", true, List.of(payerId), pageable))
        .thenReturn(new PageImpl<>(List.of(), pageable, 0));

    Page<PaymentSummary> result = queryService.searchPayments(null, null, null, "nadia", pageable);
    assertEquals(0, result.getTotalElements());
    verify(accountsService).findAccountIdsMatching("nadia");
    verify(paymentRepository)
        .searchPayments(null, null, "", "nadia", true, List.of(payerId), pageable);
  }
}
