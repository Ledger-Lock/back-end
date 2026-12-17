package tech.eyadsharkawy.ledgerlock.payment;

import static org.junit.jupiter.api.Assertions.assertNull;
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
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentStatus;
import tech.eyadsharkawy.ledgerlock.integration.BillerPaymentResultEvent;
import tech.eyadsharkawy.ledgerlock.payment.domain.Payment;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentAmounts;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;

class BillerPaymentResultListenerTest {

  private static final Instant NOW = Instant.parse("2026-12-17T11:30:00Z");
  private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  @AfterEach
  void clearAuth() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void completesConfirmedPaymentAndFailsRefusedPaymentUnderSystemActor() {
    PaymentLifecycleService lifecycleService = mock(PaymentLifecycleService.class);
    PaymentExecutionService executionService = mock(PaymentExecutionService.class);
    BillerPaymentResultListener listener =
        new BillerPaymentResultListener(
            lifecycleService, executionService, new SecurityActorProvider());

    Payment payment =
        new Payment(
            UUID.randomUUID(),
            "LL-CB-1",
            "idem-cb-1",
            new PaymentAmounts(new BigDecimal("50.00"), BigDecimal.ONE, BigDecimal.ZERO),
            FIXED_CLOCK);
    payment.transitionTo(PaymentStatus.FUNDS_HELD, "Hold");
    payment.transitionTo(PaymentStatus.SENT_TO_BILLER, "Sent");

    when(lifecycleService.findByPaymentReference("LL-CB-1")).thenReturn(Optional.of(payment));
    listener.onBillerPaymentResult(
        new BillerPaymentResultEvent(
            "LL-CB-1",
            "TOPUPNET",
            BillerPaymentStatus.CONFIRMED,
            "TOP-900",
            null,
            null,
            "CALLBACK"));

    verify(lifecycleService).recordBillerTransactionId(payment.id(), "TOP-900");
    verify(executionService).complete(payment.id(), "Biller confirmed payment via CALLBACK");
    assertNull(SecurityContextHolder.getContext().getAuthentication());

    listener.onBillerPaymentResult(
        new BillerPaymentResultEvent(
            "LL-CB-1",
            "NETCO",
            BillerPaymentStatus.REFUSED,
            null,
            "ERR_42",
            "Invalid account",
            "RESULT_FILE"));
    verify(executionService).fail(payment.id(), "ERR_42: Invalid account");
  }

  @Test
  void ignoresStandaloneIntegrationReferencesWithoutWalletPayment() {
    PaymentLifecycleService lifecycleService = mock(PaymentLifecycleService.class);
    PaymentExecutionService executionService = mock(PaymentExecutionService.class);
    BillerPaymentResultListener listener =
        new BillerPaymentResultListener(
            lifecycleService, executionService, new SecurityActorProvider());

    when(lifecycleService.findByPaymentReference("REF-STANDALONE")).thenReturn(Optional.empty());

    listener.onBillerPaymentResult(
        new BillerPaymentResultEvent(
            "REF-STANDALONE",
            "TOPUPNET",
            BillerPaymentStatus.CONFIRMED,
            "TOP-1",
            null,
            null,
            "CALLBACK"));

    verify(executionService, never()).complete(any(), anyString());
    verify(executionService, never()).fail(any(), anyString());
  }
}
