package tech.eyadsharkawy.ledgerlock.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tech.eyadsharkawy.ledgerlock.fees.ServiceCategory;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentResult;
import tech.eyadsharkawy.ledgerlock.integration.BillerIntegrationService;
import tech.eyadsharkawy.ledgerlock.payment.domain.Payment;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentAmounts;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;

class UnknownPaymentRetrySchedulerTest {

  private static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");
  private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  @Test
  void requeriesDueUnknownPaymentsAndResolvesEachOutcome() {
    PaymentRepository paymentRepository = mock(PaymentRepository.class);
    PaymentIntentRepository intentRepository = mock(PaymentIntentRepository.class);
    BillerIntegrationService integrationService = mock(BillerIntegrationService.class);
    PaymentExecutionService executionService = mock(PaymentExecutionService.class);
    PaymentLifecycleService lifecycleService = mock(PaymentLifecycleService.class);
    PaymentLifecycleProperties properties =
        new PaymentLifecycleProperties(
            Duration.ofSeconds(10),
            3,
            List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15)));

    UnknownPaymentRetryScheduler scheduler =
        new UnknownPaymentRetryScheduler(
            paymentRepository,
            intentRepository,
            integrationService,
            executionService,
            lifecycleService,
            properties,
            new SecurityActorProvider(),
            FIXED_CLOCK);

    Payment confirmed = unknownPayment("LL-RETRY-OK");
    Payment refused = unknownPayment("LL-RETRY-FAIL");
    Payment stillUnknown = unknownPayment("LL-RETRY-WAIT");

    PaymentEntity e1 = PaymentEntity.from(confirmed, FIXED_CLOCK);
    PaymentEntity e2 = PaymentEntity.from(refused, FIXED_CLOCK);
    PaymentEntity e3 = PaymentEntity.from(stillUnknown, FIXED_CLOCK);

    when(paymentRepository
            .findByStatusAndNextRetryAtLessThanEqualAndRetryCountLessThanOrderByNextRetryAtAsc(
                PaymentStatus.UNKNOWN, NOW, 3))
        .thenReturn(List.of(e1, e2, e3));

    UUID userId = UUID.randomUUID();
    when(intentRepository.findByPaymentId(confirmed.id()))
        .thenReturn(Optional.of(intent(confirmed.id(), userId, "LL-RETRY-OK", "ELECTROCO")));
    when(intentRepository.findByPaymentId(refused.id()))
        .thenReturn(Optional.of(intent(refused.id(), userId, "LL-RETRY-FAIL", "AQUACO")));
    when(intentRepository.findByPaymentId(stillUnknown.id()))
        .thenReturn(Optional.of(intent(stillUnknown.id(), userId, "LL-RETRY-WAIT", "ELECTROCO")));

    when(integrationService.queryStatus("ELECTROCO", "LL-RETRY-OK"))
        .thenReturn(BillerPaymentResult.confirmed("LL-RETRY-OK", "ELC-55"));
    when(integrationService.queryStatus("AQUACO", "LL-RETRY-FAIL"))
        .thenReturn(BillerPaymentResult.refused("LL-RETRY-FAIL", "NOT_FOUND", "Unpaid"));
    when(integrationService.queryStatus("ELECTROCO", "LL-RETRY-WAIT"))
        .thenReturn(BillerPaymentResult.unknown("LL-RETRY-WAIT", "STILL_PENDING", "Try later"));

    int processed = scheduler.retryDueUnknownPayments();

    assertEquals(3, processed);
    verify(lifecycleService).recordBillerTransactionId(confirmed.id(), "ELC-55");
    verify(executionService)
        .complete(confirmed.id(), "Resolved UNKNOWN payment via scheduled re-query");
    verify(executionService).fail(refused.id(), "NOT_FOUND: Unpaid");
    verify(executionService).markUnknown(stillUnknown.id(), "STILL_PENDING: Try later");
    verify(executionService, never()).fail(eq(stillUnknown.id()), any());
  }

  @Test
  void schedulesNextRetryWhenStatusQueryFails() {
    PaymentRepository paymentRepository = mock(PaymentRepository.class);
    PaymentIntentRepository intentRepository = mock(PaymentIntentRepository.class);
    BillerIntegrationService integrationService = mock(BillerIntegrationService.class);
    PaymentExecutionService executionService = mock(PaymentExecutionService.class);
    PaymentLifecycleService lifecycleService = mock(PaymentLifecycleService.class);
    PaymentLifecycleProperties properties =
        new PaymentLifecycleProperties(
            Duration.ofSeconds(10),
            3,
            List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15)));
    UnknownPaymentRetryScheduler scheduler =
        new UnknownPaymentRetryScheduler(
            paymentRepository,
            intentRepository,
            integrationService,
            executionService,
            lifecycleService,
            properties,
            new SecurityActorProvider(),
            FIXED_CLOCK);
    Payment payment = unknownPayment("LL-RETRY-NETWORK-FAILURE");
    PaymentEntity entity = PaymentEntity.from(payment, FIXED_CLOCK);
    UUID userId = UUID.randomUUID();

    when(paymentRepository
            .findByStatusAndNextRetryAtLessThanEqualAndRetryCountLessThanOrderByNextRetryAtAsc(
                PaymentStatus.UNKNOWN, NOW, 3))
        .thenReturn(List.of(entity));
    when(intentRepository.findByPaymentId(payment.id()))
        .thenReturn(
            Optional.of(intent(payment.id(), userId, payment.paymentReference(), "ELECTROCO")));
    when(integrationService.queryStatus("ELECTROCO", payment.paymentReference()))
        .thenThrow(new IllegalStateException("Biller unavailable"));

    int processed = scheduler.retryDueUnknownPayments();

    assertEquals(1, processed);
    verify(executionService)
        .markUnknown(payment.id(), "Biller status re-query failed; retry scheduled");
  }

  private static Payment unknownPayment(String ref) {
    Payment p =
        new Payment(
            UUID.randomUUID(),
            ref,
            "idem-" + ref,
            new PaymentAmounts(new BigDecimal("50.00"), new BigDecimal("2.50"), BigDecimal.ZERO),
            FIXED_CLOCK);
    p.transitionTo(PaymentStatus.FUNDS_HELD, "Hold");
    p.transitionTo(PaymentStatus.SENT_TO_BILLER, "Sent");
    p.transitionTo(PaymentStatus.UNKNOWN, "Timeout", 3, Duration.ofMinutes(1));
    return p;
  }

  private static PaymentIntentEntity intent(
      UUID paymentId, UUID userId, String ref, String billerCode) {
    return PaymentIntentEntity.create(
        new PaymentRequest(
            ref,
            "idem-" + ref,
            userId,
            userId,
            billerCode,
            ServiceCategory.ELECTRICITY,
            new BigDecimal("50.00"),
            "12345678"),
        paymentId,
        NOW);
  }
}
