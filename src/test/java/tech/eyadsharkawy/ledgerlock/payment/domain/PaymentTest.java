package tech.eyadsharkawy.ledgerlock.payment.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PaymentTest {

  private static final Instant NOW = Instant.parse("2026-12-16T10:00:00.123456789Z");
  private static final Instant NOW_MICROS = Instant.parse("2026-12-16T10:00:00.123456Z");

  @Test
  void startsInitiatedScalesMonetaryAmountsAndRecordsTransitions() {
    Payment payment =
        new Payment(
            UUID.randomUUID(),
            "LL-123",
            "idem-123",
            new PaymentAmounts(
                new BigDecimal("100.125"), new BigDecimal("2.5"), new BigDecimal("1.004")),
            Clock.fixed(NOW, ZoneOffset.UTC));

    assertEquals(new BigDecimal("100.13"), payment.billAmount());
    assertEquals(new BigDecimal("2.50"), payment.serviceFee());
    assertEquals(new BigDecimal("102.63"), payment.totalAmount());
    assertEquals(new BigDecimal("1.00"), payment.agentCommission());
    assertEquals(0, payment.retryCount());
    assertNull(payment.nextRetryAt());

    PaymentStateTransition held = payment.transitionTo(PaymentStatus.FUNDS_HELD, "Funds reserved");
    payment.transitionTo(PaymentStatus.SENT_TO_BILLER, "Request dispatched");
    payment.transitionTo(PaymentStatus.COMPLETED, "Biller confirmed payment");

    assertEquals(PaymentStatus.COMPLETED, payment.status());
    assertEquals(3, payment.stateHistory().size());
    assertEquals(PaymentStatus.INITIATED, held.fromStatus());
    assertEquals(PaymentStatus.FUNDS_HELD, held.toStatus());
    assertEquals("Funds reserved", held.reason());
    assertEquals(NOW_MICROS, held.transitionedAt());
  }

  @Test
  void rejectsPaymentAmountsOutsideDatabasePrecision() {
    BigDecimal maximum = new BigDecimal("99999999999999999.99");
    BigDecimal outsidePrecision = new BigDecimal("100000000000000000.00");
    BigDecimal oneCent = new BigDecimal("0.01");

    assertThrows(
        IllegalArgumentException.class,
        () -> new PaymentAmounts(outsidePrecision, BigDecimal.ZERO, BigDecimal.ZERO));
    assertThrows(
        IllegalArgumentException.class,
        () -> new PaymentAmounts(maximum, oneCent, BigDecimal.ZERO));
    assertThrows(
        IllegalArgumentException.class,
        () -> new PaymentAmounts(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
  }

  @Test
  void rejectsTransitionThatSkipsFundsHeld() {
    Payment payment = newPayment();

    assertThrows(
        InvalidPaymentTransitionException.class,
        () -> payment.transitionTo(PaymentStatus.COMPLETED, "Cannot skip payment steps"));

    assertEquals(PaymentStatus.INITIATED, payment.status());
    assertEquals(0, payment.stateHistory().size());
  }

  @Test
  void supportsRejectedFromInitiatedAndBlocksFurtherTransitions() {
    Payment payment = newPayment();

    payment.transitionTo(PaymentStatus.REJECTED, "Velocity limit exceeded");

    assertEquals(PaymentStatus.REJECTED, payment.status());
    assertThrows(
        InvalidPaymentTransitionException.class,
        () -> payment.transitionTo(PaymentStatus.FUNDS_HELD, "Cannot resume rejected"));
  }

  @Test
  void enforcesUnknownRetryLimitAndSchedulesNextRetryAt() {
    Payment payment = newPayment();
    payment.transitionTo(PaymentStatus.FUNDS_HELD, "Funds reserved");
    payment.transitionTo(PaymentStatus.SENT_TO_BILLER, "Request dispatched");

    payment.transitionTo(PaymentStatus.UNKNOWN, "Timeout 10s", 3, Duration.ofMinutes(1));
    assertEquals(PaymentStatus.UNKNOWN, payment.status());
    assertEquals(0, payment.retryCount());
    assertEquals(NOW_MICROS.plus(Duration.ofMinutes(1)), payment.nextRetryAt());

    payment.transitionTo(PaymentStatus.UNKNOWN, "Retry 1 timeout", 3, Duration.ofMinutes(5));
    assertEquals(1, payment.retryCount());
    assertEquals(NOW_MICROS.plus(Duration.ofMinutes(5)), payment.nextRetryAt());

    payment.transitionTo(PaymentStatus.UNKNOWN, "Retry 2 timeout", 3, Duration.ofMinutes(15));
    assertEquals(2, payment.retryCount());
    assertEquals(NOW_MICROS.plus(Duration.ofMinutes(15)), payment.nextRetryAt());

    payment.transitionTo(PaymentStatus.UNKNOWN, "Retry 3 timeout", 3, null);
    assertEquals(3, payment.retryCount());
    assertNull(payment.nextRetryAt());

    assertThrows(
        InvalidPaymentTransitionException.class,
        () -> payment.transitionTo(PaymentStatus.UNKNOWN, "Retry 4 disallowed", 3, null));
    assertThrows(
        InvalidPaymentTransitionException.class,
        () -> payment.transitionTo(PaymentStatus.UNKNOWN, "No-arg retry disallowed"));
  }

  @Test
  void allowsUnknownToResolveToCompletedOrFailedAndClearsNextRetryAt() {
    Payment completedFromUnknown = paymentIn(PaymentStatus.UNKNOWN);
    completedFromUnknown.transitionTo(PaymentStatus.COMPLETED, "Re-query confirmed settlement");
    assertEquals(PaymentStatus.COMPLETED, completedFromUnknown.status());
    assertNull(completedFromUnknown.nextRetryAt());

    Payment failedFromUnknown = paymentIn(PaymentStatus.UNKNOWN);
    failedFromUnknown.transitionTo(PaymentStatus.FAILED, "Re-query confirmed failure");
    assertEquals(PaymentStatus.FAILED, failedFromUnknown.status());
    assertNull(failedFromUnknown.nextRetryAt());
    failedFromUnknown.transitionTo(PaymentStatus.REFUNDED, "Hold released");
    assertEquals(PaymentStatus.REFUNDED, failedFromUnknown.status());
  }

  @Test
  void requiresRefundRequestBeforeCompletionCanBeRefunded() {
    Payment payment = paymentIn(PaymentStatus.COMPLETED);

    assertThrows(
        InvalidPaymentTransitionException.class,
        () -> payment.transitionTo(PaymentStatus.REFUNDED, "Bypass support approval"));

    payment.transitionTo(PaymentStatus.REFUND_REQUESTED, "Customer requested refund");
    assertEquals(PaymentStatus.REFUND_REQUESTED, payment.status());
    payment.transitionTo(PaymentStatus.COMPLETED, "Support rejected refund");
    assertEquals(PaymentStatus.COMPLETED, payment.status());

    payment.transitionTo(PaymentStatus.REFUND_REQUESTED, "Customer appealed refund decision");
    payment.transitionTo(PaymentStatus.REFUNDED, "Support approved refund");

    assertEquals(PaymentStatus.REFUNDED, payment.status());
    assertThrows(
        InvalidPaymentTransitionException.class,
        () -> payment.transitionTo(PaymentStatus.COMPLETED, "Refunded payment is terminal"));
  }

  @Test
  void doesNotAllowRefundRequestFromAnUnsettledPayment() {
    Payment payment = paymentIn(PaymentStatus.UNKNOWN);

    assertThrows(
        InvalidPaymentTransitionException.class,
        () -> payment.transitionTo(PaymentStatus.REFUND_REQUESTED, "Customer requested refund"));

    assertEquals(PaymentStatus.UNKNOWN, payment.status());
  }

  @Test
  void doesNotAllowUnknownPaymentToBeRefundedDirectly() {
    Payment payment = paymentIn(PaymentStatus.UNKNOWN);

    assertThrows(
        InvalidPaymentTransitionException.class,
        () -> payment.transitionTo(PaymentStatus.REFUNDED, "Timeout is not a failure"));

    assertEquals(PaymentStatus.UNKNOWN, payment.status());
  }

  @Test
  void validatesConstructorRestoreAndTransitionArguments() {
    Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    UUID id = UUID.randomUUID();
    PaymentAmounts standardAmounts =
        new PaymentAmounts(BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ZERO);
    String longReference = "R".repeat(65);
    String longKey = "K".repeat(129);
    BigDecimal negativeAmount = new BigDecimal("-0.01");
    BigDecimal subCentBillAmount = new BigDecimal("0.001");

    assertThrows(
        IllegalArgumentException.class,
        () -> new Payment(id, "   ", "idem-1", standardAmounts, clock));
    assertThrows(
        IllegalArgumentException.class,
        () -> new Payment(id, longReference, "idem-1", standardAmounts, clock));
    assertThrows(
        IllegalArgumentException.class, () -> new Payment(id, "LL-1", " ", standardAmounts, clock));
    assertThrows(
        IllegalArgumentException.class,
        () -> new Payment(id, "LL-1", longKey, standardAmounts, clock));
    assertThrows(
        IllegalArgumentException.class,
        () -> new PaymentAmounts(negativeAmount, BigDecimal.ONE, BigDecimal.ZERO));
    assertThrows(
        IllegalArgumentException.class,
        () -> new PaymentAmounts(subCentBillAmount, BigDecimal.ZERO, BigDecimal.ZERO));

    Payment payment = newPayment();
    String longReason = "a".repeat(501);
    Duration negativeDelay = Duration.ofSeconds(-1);
    assertThrows(
        IllegalArgumentException.class,
        () -> payment.transitionTo(PaymentStatus.FUNDS_HELD, "   "));
    assertThrows(
        IllegalArgumentException.class,
        () -> payment.transitionTo(PaymentStatus.FUNDS_HELD, longReason));
    assertThrows(
        IllegalArgumentException.class,
        () -> payment.transitionTo(PaymentStatus.FUNDS_HELD, "ok", -1, null));
    assertThrows(
        IllegalArgumentException.class,
        () -> payment.transitionTo(PaymentStatus.FUNDS_HELD, "ok", 3, Duration.ZERO));
    assertThrows(
        IllegalArgumentException.class,
        () -> payment.transitionTo(PaymentStatus.FUNDS_HELD, "ok", 3, negativeDelay));

    assertThrows(
        IllegalArgumentException.class,
        () ->
            new PaymentStateTransition(PaymentStatus.INITIATED, PaymentStatus.FUNDS_HELD, "", NOW));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new PaymentStateTransition(
                PaymentStatus.INITIATED, PaymentStatus.FUNDS_HELD, longReason, NOW));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new PaymentStateTransition(
                PaymentStatus.INITIATED, PaymentStatus.COMPLETED, "invalid jump", NOW));

    assertThrows(IllegalArgumentException.class, () -> new PaymentRetryState(-1, null));

    PaymentRetryState initialRetryState = PaymentRetryState.initial();
    List<PaymentStateTransition> nullElementList = new ArrayList<>();
    nullElementList.add(null);
    assertThrows(
        NullPointerException.class,
        () ->
            Payment.restore(
                id, "LL-1", "idem-1", standardAmounts, initialRetryState, nullElementList, clock));

    List<PaymentStateTransition> wrongSequence =
        List.of(
            new PaymentStateTransition(
                PaymentStatus.FUNDS_HELD, PaymentStatus.SENT_TO_BILLER, "Out of order", NOW));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            Payment.restore(
                id, "LL-1", "idem-1", standardAmounts, initialRetryState, wrongSequence, clock));
  }

  private Payment paymentIn(PaymentStatus targetStatus) {
    Payment payment = newPayment();
    if (targetStatus == PaymentStatus.COMPLETED) {
      payment.transitionTo(PaymentStatus.FUNDS_HELD, "Test setup");
      payment.transitionTo(PaymentStatus.SENT_TO_BILLER, "Test setup");
      payment.transitionTo(PaymentStatus.COMPLETED, "Test setup");
      return payment;
    }
    if (targetStatus == PaymentStatus.UNKNOWN) {
      payment.transitionTo(PaymentStatus.FUNDS_HELD, "Test setup");
      payment.transitionTo(PaymentStatus.SENT_TO_BILLER, "Test setup");
      payment.transitionTo(PaymentStatus.UNKNOWN, "Test setup", 3, Duration.ofMinutes(1));
      return payment;
    }
    throw new IllegalArgumentException("Unsupported test status: " + targetStatus);
  }

  private Payment newPayment() {
    return new Payment(
        UUID.randomUUID(),
        "LL-123",
        "idem-" + UUID.randomUUID(),
        new PaymentAmounts(new BigDecimal("100.00"), new BigDecimal("2.50"), BigDecimal.ZERO),
        Clock.fixed(NOW, ZoneOffset.UTC));
  }
}
