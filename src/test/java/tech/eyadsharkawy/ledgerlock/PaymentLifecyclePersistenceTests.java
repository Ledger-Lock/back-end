package tech.eyadsharkawy.ledgerlock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tech.eyadsharkawy.ledgerlock.payment.PaymentLifecycleService;
import tech.eyadsharkawy.ledgerlock.payment.domain.InvalidPaymentTransitionException;
import tech.eyadsharkawy.ledgerlock.payment.domain.Payment;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class PaymentLifecyclePersistenceTests {

  @Autowired private PaymentLifecycleService paymentLifecycleService;

  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void persistsPaymentStateAndEveryLifecycleTransition() {
    Payment payment = paymentLifecycleService.createPayment(reference());

    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.FUNDS_HELD, "Funds reserved");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.SENT_TO_BILLER, "Request dispatched");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.COMPLETED, "Biller confirmed payment");

    Payment reloaded = paymentLifecycleService.getPayment(payment.id());
    assertEquals(PaymentStatus.COMPLETED, reloaded.status());
    assertEquals(3, reloaded.stateHistory().size());
    assertEquals(3L, historyCount(payment.id()));
  }

  @Test
  void rejectsIllegalTransitionWithoutChangingPersistedPayment() {
    Payment payment = paymentLifecycleService.createPayment(reference());

    assertThrows(
        InvalidPaymentTransitionException.class,
        () ->
            paymentLifecycleService.transitionPayment(
                payment.id(), PaymentStatus.COMPLETED, "Cannot skip payment steps"));

    Payment reloaded = paymentLifecycleService.getPayment(payment.id());
    assertEquals(PaymentStatus.INITIATED, reloaded.status());
    assertEquals(0L, historyCount(payment.id()));
  }

  @Test
  void persistsFailureAndRefundAsSeparateTransitions() {
    Payment payment = paymentLifecycleService.createPayment(reference());

    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.FUNDS_HELD, "Funds reserved");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.SENT_TO_BILLER, "Request dispatched");
    paymentLifecycleService.transitionPayment(payment.id(), PaymentStatus.FAILED, "Biller refused");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.REFUNDED, "Hold released");

    Payment reloaded = paymentLifecycleService.getPayment(payment.id());
    assertEquals(PaymentStatus.REFUNDED, reloaded.status());
    assertEquals(PaymentStatus.FAILED, reloaded.stateHistory().get(2).toStatus());
    assertEquals(PaymentStatus.REFUNDED, reloaded.stateHistory().get(3).toStatus());
    assertEquals(4L, historyCount(payment.id()));
  }

  @Test
  void persistsUnknownRetriesUntilBillerConfirmsFailure() {
    Payment payment = paymentLifecycleService.createPayment(reference());
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.FUNDS_HELD, "Funds reserved");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.SENT_TO_BILLER, "Request dispatched");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.UNKNOWN, "Biller timed out");

    Payment unknown = paymentLifecycleService.getPayment(payment.id());
    assertEquals(PaymentStatus.UNKNOWN, unknown.status());
    assertEquals(PaymentStatus.UNKNOWN, unknown.stateHistory().getLast().toStatus());

    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.UNKNOWN, "Biller status still pending");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.FAILED, "Biller confirmed failure");

    Payment resolved = paymentLifecycleService.getPayment(payment.id());
    assertEquals(PaymentStatus.FAILED, resolved.status());
    assertEquals(5, resolved.stateHistory().size());
    assertEquals(5L, historyCount(payment.id()));
  }

  @Test
  void persistsUnknownResolutionToCompleted() {
    Payment payment = paymentLifecycleService.createPayment(reference());
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.FUNDS_HELD, "Funds reserved");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.SENT_TO_BILLER, "Request dispatched");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.UNKNOWN, "Biller timed out");

    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.COMPLETED, "Biller confirmed success");

    Payment resolved = paymentLifecycleService.getPayment(payment.id());
    assertEquals(PaymentStatus.COMPLETED, resolved.status());
    assertEquals(PaymentStatus.UNKNOWN, resolved.stateHistory().get(2).toStatus());
    assertEquals(PaymentStatus.COMPLETED, resolved.stateHistory().getLast().toStatus());
    assertEquals(4L, historyCount(payment.id()));
  }

  @Test
  void doesNotPersistARefundForAnUnknownPayment() {
    Payment payment = paymentLifecycleService.createPayment(reference());
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.FUNDS_HELD, "Funds reserved");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.SENT_TO_BILLER, "Request dispatched");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.UNKNOWN, "Biller timed out");

    assertThrows(
        InvalidPaymentTransitionException.class,
        () ->
            paymentLifecycleService.transitionPayment(
                payment.id(), PaymentStatus.REFUNDED, "Do not refund an unresolved payment"));

    Payment unchanged = paymentLifecycleService.getPayment(payment.id());
    assertEquals(PaymentStatus.UNKNOWN, unchanged.status());
    assertEquals(3L, historyCount(payment.id()));
  }

  private long historyCount(UUID paymentId) {
    Long count =
        jdbcTemplate.queryForObject(
            "select count(*) from payment_state_history where payment_id = ?",
            Long.class,
            paymentId);
    return count == null ? 0 : count;
  }

  private String reference() {
    return "LL-" + UUID.randomUUID();
  }
}
