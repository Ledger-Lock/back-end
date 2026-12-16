package tech.eyadsharkawy.ledgerlock.payment.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PaymentTest {

  private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

  @Test
  void startsInitiatedAndRecordsSuccessfulLifecycleTransitions() {
    Payment payment = newPayment();

    payment.transitionTo(PaymentStatus.FUNDS_HELD, "Funds reserved");
    payment.transitionTo(PaymentStatus.SENT_TO_BILLER, "Request dispatched");
    payment.transitionTo(PaymentStatus.COMPLETED, "Biller confirmed payment");

    assertEquals(PaymentStatus.COMPLETED, payment.status());
    assertEquals(3, payment.stateHistory().size());
    assertEquals(PaymentStatus.INITIATED, payment.stateHistory().getFirst().fromStatus());
    assertEquals(PaymentStatus.FUNDS_HELD, payment.stateHistory().getFirst().toStatus());
    assertEquals("Funds reserved", payment.stateHistory().getFirst().reason());
    assertEquals(NOW, payment.stateHistory().getFirst().transitionedAt());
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
  void permitsUnknownToRemainUnknownWhileStatusIsRechecked() {
    Payment payment = paymentIn(PaymentStatus.UNKNOWN);
    int previousTransitionCount = payment.stateHistory().size();

    payment.transitionTo(PaymentStatus.UNKNOWN, "Biller still has no final result");

    assertEquals(PaymentStatus.UNKNOWN, payment.status());
    assertEquals(previousTransitionCount + 1, payment.stateHistory().size());
  }

  @Test
  void permitsSupportRefundAfterCompletion() {
    Payment payment = paymentIn(PaymentStatus.COMPLETED);

    payment.transitionTo(PaymentStatus.REFUNDED, "Support approved refund");

    assertEquals(PaymentStatus.REFUNDED, payment.status());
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
  void doesNotAllowTransitionsFromTerminalStates() {
    Payment rejectedPayment = paymentIn(PaymentStatus.REJECTED);
    Payment refundedPayment = paymentIn(PaymentStatus.REFUNDED);

    assertThrows(
        InvalidPaymentTransitionException.class,
        () -> rejectedPayment.transitionTo(PaymentStatus.FUNDS_HELD, "Rejected payment"));
    assertThrows(
        InvalidPaymentTransitionException.class,
        () -> refundedPayment.transitionTo(PaymentStatus.COMPLETED, "Refunded payment"));
  }

  private Payment paymentIn(PaymentStatus targetStatus) {
    Payment payment = newPayment();
    PaymentStatus currentStatus = PaymentStatus.INITIATED;
    for (PaymentStatus nextStatus : PaymentStatus.values()) {
      if (currentStatus.canTransitionTo(nextStatus) && nextStatus == targetStatus) {
        payment.transitionTo(nextStatus, "Test setup");
        return payment;
      }
    }
    if (targetStatus == PaymentStatus.COMPLETED) {
      payment.transitionTo(PaymentStatus.FUNDS_HELD, "Test setup");
      payment.transitionTo(PaymentStatus.SENT_TO_BILLER, "Test setup");
      payment.transitionTo(PaymentStatus.COMPLETED, "Test setup");
      return payment;
    }
    if (targetStatus == PaymentStatus.UNKNOWN || targetStatus == PaymentStatus.FAILED) {
      payment.transitionTo(PaymentStatus.FUNDS_HELD, "Test setup");
      payment.transitionTo(PaymentStatus.SENT_TO_BILLER, "Test setup");
      payment.transitionTo(targetStatus, "Test setup");
      return payment;
    }
    if (targetStatus == PaymentStatus.REFUNDED) {
      payment.transitionTo(PaymentStatus.FUNDS_HELD, "Test setup");
      payment.transitionTo(PaymentStatus.SENT_TO_BILLER, "Test setup");
      payment.transitionTo(PaymentStatus.FAILED, "Test setup");
      payment.transitionTo(PaymentStatus.REFUNDED, "Test setup");
      return payment;
    }
    throw new IllegalArgumentException("Unsupported test status: " + targetStatus);
  }

  private Payment newPayment() {
    return new Payment(UUID.randomUUID(), "LL-123", Clock.fixed(NOW, ZoneOffset.UTC));
  }
}
