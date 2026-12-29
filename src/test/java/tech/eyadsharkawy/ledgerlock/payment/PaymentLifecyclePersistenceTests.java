package tech.eyadsharkawy.ledgerlock.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tech.eyadsharkawy.ledgerlock.payment.domain.IdempotencyKeyConflictException;
import tech.eyadsharkawy.ledgerlock.payment.domain.InvalidPaymentTransitionException;
import tech.eyadsharkawy.ledgerlock.payment.domain.Payment;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;
import tech.eyadsharkawy.ledgerlock.testsupport.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class PaymentLifecyclePersistenceTests {

  @Autowired private PaymentLifecycleService paymentLifecycleService;

  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void persistsPaymentStateAndEveryLifecycleTransition() {
    String reference = reference();
    Payment payment =
        paymentLifecycleService.createPayment(
            reference,
            idempotencyKey(),
            new BigDecimal("200.00"),
            new BigDecimal("2.50"),
            new BigDecimal("1.00"));

    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.FUNDS_HELD, "Funds reserved");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.SENT_TO_BILLER, "Request dispatched");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.COMPLETED, "Biller confirmed payment");

    Payment reloaded = paymentLifecycleService.getPayment(payment.id());
    Payment byReference = paymentLifecycleService.getPaymentByReference(reference);
    assertEquals(PaymentStatus.COMPLETED, reloaded.status());
    assertEquals(reloaded.id(), byReference.id());
    assertEquals(new BigDecimal("202.50"), reloaded.totalAmount());
    assertEquals(new BigDecimal("1.00"), reloaded.agentCommission());
    assertEquals(3, reloaded.stateHistory().size());
    assertEquals(3L, historyCount(payment.id()));
  }

  @Test
  void returnsExistingPaymentWhenIdempotencyKeyIsReusedForIdenticalRequest() {
    String key = idempotencyKey();
    String paymentReference = reference();
    BigDecimal billAmount = new BigDecimal("100.00");
    BigDecimal serviceFee = new BigDecimal("2.50");
    BigDecimal agentCommission = BigDecimal.ONE;
    Payment first =
        paymentLifecycleService.createPayment(
            paymentReference, key, billAmount, serviceFee, agentCommission);

    Payment duplicate =
        paymentLifecycleService.createPayment(
            reference(),
            key,
            new BigDecimal("100.0"),
            new BigDecimal("2.5"),
            new BigDecimal("1.00"));

    assertEquals(first.id(), duplicate.id());
    assertEquals(first.paymentReference(), duplicate.paymentReference());
    assertEquals(first.totalAmount(), duplicate.totalAmount());
    assertEquals(1L, paymentCountByIdempotencyKey(key));
  }

  @Test
  void rejectsDifferentPaymentDataWhenAnIdempotencyKeyIsReused() {
    String key = idempotencyKey();
    String paymentReference = reference();
    BigDecimal billAmount = new BigDecimal("100.00");
    BigDecimal serviceFee = new BigDecimal("2.50");
    BigDecimal agentCommission = BigDecimal.ONE;
    paymentLifecycleService.createPayment(
        paymentReference, key, billAmount, serviceFee, agentCommission);

    String retryReference = reference();
    BigDecimal differentBill = new BigDecimal("999.00");
    BigDecimal differentFee = new BigDecimal("5.00");
    BigDecimal differentCommission = BigDecimal.ZERO;

    assertThrows(
        IdempotencyKeyConflictException.class,
        () ->
            paymentLifecycleService.createPayment(
                retryReference, key, differentBill, serviceFee, agentCommission));
    assertThrows(
        IdempotencyKeyConflictException.class,
        () ->
            paymentLifecycleService.createPayment(
                retryReference, key, billAmount, differentFee, agentCommission));
    assertThrows(
        IdempotencyKeyConflictException.class,
        () ->
            paymentLifecycleService.createPayment(
                retryReference, key, billAmount, serviceFee, differentCommission));
    assertEquals(1L, paymentCountByIdempotencyKey(key));
  }

  @Test
  void serializesConcurrentIdenticalPaymentRequests() throws Exception {
    int requestCount = 8;
    String key = idempotencyKey();
    BigDecimal billAmount = new BigDecimal("100.00");
    BigDecimal serviceFee = new BigDecimal("2.50");
    BigDecimal agentCommission = BigDecimal.ONE;
    CountDownLatch ready = new CountDownLatch(requestCount);
    CountDownLatch startGate = new CountDownLatch(1);
    List<Future<Payment>> requests = new ArrayList<>();

    try (ExecutorService executor = Executors.newFixedThreadPool(requestCount)) {
      for (int index = 0; index < requestCount; index++) {
        requests.add(
            executor.submit(
                () -> {
                  ready.countDown();
                  if (!startGate.await(10, TimeUnit.SECONDS)) {
                    throw new AssertionError("Concurrent requests did not start in time");
                  }
                  return paymentLifecycleService.createPayment(
                      reference(), key, billAmount, serviceFee, agentCommission);
                }));
      }
      assertTrue(ready.await(10, TimeUnit.SECONDS));
      startGate.countDown();
      Payment firstCompleted = requests.getFirst().get(20, TimeUnit.SECONDS);

      for (Future<Payment> request : requests) {
        Payment result = request.get(20, TimeUnit.SECONDS);
        assertEquals(firstCompleted.id(), result.id());
        assertEquals(firstCompleted.paymentReference(), result.paymentReference());
      }
    }

    assertEquals(1L, paymentCountByIdempotencyKey(key));
  }

  @Test
  void serializesConcurrentConflictingPaymentRequests() throws Exception {
    String key = idempotencyKey();
    BigDecimal serviceFee = new BigDecimal("2.50");
    BigDecimal agentCommission = BigDecimal.ONE;
    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch startGate = new CountDownLatch(1);

    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      Future<Payment> first =
          executor.submit(
              () -> {
                ready.countDown();
                if (!startGate.await(10, TimeUnit.SECONDS)) {
                  throw new AssertionError("Concurrent request did not start in time");
                }
                return paymentLifecycleService.createPayment(
                    reference(), key, new BigDecimal("100.00"), serviceFee, agentCommission);
              });
      Future<Payment> second =
          executor.submit(
              () -> {
                ready.countDown();
                if (!startGate.await(10, TimeUnit.SECONDS)) {
                  throw new AssertionError("Concurrent request did not start in time");
                }
                return paymentLifecycleService.createPayment(
                    reference(), key, new BigDecimal("250.00"), serviceFee, agentCommission);
              });

      assertTrue(ready.await(10, TimeUnit.SECONDS));
      startGate.countDown();

      int succeeded = 0;
      int conflicted = 0;
      for (Future<Payment> future : List.of(first, second)) {
        try {
          assertNotNull(future.get(20, TimeUnit.SECONDS));
          succeeded++;
        } catch (ExecutionException ex) {
          assertInstanceOf(IdempotencyKeyConflictException.class, ex.getCause());
          conflicted++;
        }
      }
      assertEquals(1, succeeded);
      assertEquals(1, conflicted);
    }

    assertEquals(1L, paymentCountByIdempotencyKey(key));
  }

  @Test
  void rejectsIllegalTransitionWithoutChangingPersistedPayment() {
    Payment payment = createDefaultPayment();
    UUID paymentId = payment.id();

    assertThrows(
        InvalidPaymentTransitionException.class,
        () ->
            paymentLifecycleService.transitionPayment(
                paymentId, PaymentStatus.COMPLETED, "Cannot skip payment steps"));

    Payment reloaded = paymentLifecycleService.getPayment(paymentId);
    assertEquals(PaymentStatus.INITIATED, reloaded.status());
    assertEquals(0L, historyCount(paymentId));
  }

  @Test
  void rejectsTransitionAndLookupForUnknownPayment() {
    UUID unknownPaymentId = UUID.randomUUID();

    assertThrows(
        NoSuchElementException.class,
        () ->
            paymentLifecycleService.transitionPayment(
                unknownPaymentId, PaymentStatus.FUNDS_HELD, "Funds reserved"));
    assertThrows(
        NoSuchElementException.class, () -> paymentLifecycleService.getPayment(unknownPaymentId));
    assertThrows(
        NoSuchElementException.class,
        () -> paymentLifecycleService.getPaymentByReference("LL-DOES-NOT-EXIST"));
  }

  @Test
  void persistsFailureAndRefundAsSeparateTransitions() {
    Payment payment = createDefaultPayment();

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
  void persistsRefundRequestRejectionResubmissionAndApprovalTransitions() {
    Payment payment = createDefaultPayment();

    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.FUNDS_HELD, "Funds reserved");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.SENT_TO_BILLER, "Request dispatched");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.COMPLETED, "Biller confirmed payment");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.REFUND_REQUESTED, "Customer requested refund");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.COMPLETED, "Support rejected refund");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.REFUND_REQUESTED, "Customer appealed refund");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.REFUNDED, "Support approved refund");

    Payment reloaded = paymentLifecycleService.getPayment(payment.id());
    assertEquals(PaymentStatus.REFUNDED, reloaded.status());
    assertEquals(PaymentStatus.REFUND_REQUESTED, reloaded.stateHistory().get(3).toStatus());
    assertEquals(PaymentStatus.COMPLETED, reloaded.stateHistory().get(4).toStatus());
    assertEquals(PaymentStatus.REFUND_REQUESTED, reloaded.stateHistory().get(5).toStatus());
    assertEquals(7L, historyCount(payment.id()));
  }

  @Test
  void enforcesUnknownRetryLimitAndClearsScheduleOnResolution() {
    Payment payment = createDefaultPayment();

    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.FUNDS_HELD, "Funds reserved");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.SENT_TO_BILLER, "Request dispatched");

    Payment unknown =
        paymentLifecycleService.transitionPayment(
            payment.id(), PaymentStatus.UNKNOWN, "Read timeout 10s");
    assertNotNull(unknown.nextRetryAt());
    assertEquals(0, unknown.retryCount());

    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.UNKNOWN, "Retry 1 timeout");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.UNKNOWN, "Retry 2 timeout");
    Payment thirdRetry =
        paymentLifecycleService.transitionPayment(
            payment.id(), PaymentStatus.UNKNOWN, "Retry 3 timeout");
    assertEquals(3, thirdRetry.retryCount());
    assertNull(thirdRetry.nextRetryAt());

    UUID paymentId = payment.id();
    assertThrows(
        InvalidPaymentTransitionException.class,
        () ->
            paymentLifecycleService.transitionPayment(
                paymentId, PaymentStatus.UNKNOWN, "Retry 4 exceeds max"));

    Payment completed =
        paymentLifecycleService.transitionPayment(
            payment.id(), PaymentStatus.COMPLETED, "Callback confirmed settlement");
    assertEquals(PaymentStatus.COMPLETED, completed.status());
    assertNull(completed.nextRetryAt());
  }

  @Test
  void persistsUnknownRetriesUntilBillerConfirmsFailure() {
    Payment payment = createDefaultPayment();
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
    assertEquals(1, resolved.retryCount());
    assertNull(resolved.nextRetryAt());
    assertEquals(5, resolved.stateHistory().size());
    assertEquals(5L, historyCount(payment.id()));
  }

  @Test
  void persistsUnknownResolutionToCompleted() {
    Payment payment = createDefaultPayment();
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
    assertEquals(0, resolved.retryCount());
    assertNull(resolved.nextRetryAt());
    assertEquals(PaymentStatus.UNKNOWN, resolved.stateHistory().get(2).toStatus());
    assertEquals(PaymentStatus.COMPLETED, resolved.stateHistory().getLast().toStatus());
    assertEquals(4L, historyCount(payment.id()));
  }

  @Test
  void doesNotPersistARefundForAnUnknownPayment() {
    Payment payment = createDefaultPayment();
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.FUNDS_HELD, "Funds reserved");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.SENT_TO_BILLER, "Request dispatched");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.UNKNOWN, "Biller timed out");

    UUID paymentId = payment.id();
    assertThrows(
        InvalidPaymentTransitionException.class,
        () ->
            paymentLifecycleService.transitionPayment(
                paymentId, PaymentStatus.REFUNDED, "Do not refund an unresolved payment"));

    Payment unchanged = paymentLifecycleService.getPayment(paymentId);
    assertEquals(PaymentStatus.UNKNOWN, unchanged.status());
    assertNotNull(unchanged.nextRetryAt());
    assertEquals(3L, historyCount(paymentId));
  }

  @Test
  void serializesConcurrentTransitionsWithPessimisticLock() throws Exception {
    Payment payment = createDefaultPayment();
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.FUNDS_HELD, "Funds reserved");
    paymentLifecycleService.transitionPayment(
        payment.id(), PaymentStatus.SENT_TO_BILLER, "Request dispatched");

    CountDownLatch startGate = new CountDownLatch(1);
    int successCount = 0;
    int invalidTransitionCount = 0;

    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      Future<Throwable> completeFuture =
          executor.submit(
              () -> attemptTransition(startGate, payment.id(), PaymentStatus.COMPLETED));
      Future<Throwable> failFuture =
          executor.submit(() -> attemptTransition(startGate, payment.id(), PaymentStatus.FAILED));

      startGate.countDown();

      for (Future<Throwable> future : List.of(completeFuture, failFuture)) {
        Throwable error = future.get(10, TimeUnit.SECONDS);
        if (error == null) {
          successCount++;
        } else if (error instanceof InvalidPaymentTransitionException) {
          invalidTransitionCount++;
        } else {
          throw new AssertionError("Unexpected exception during concurrent transition", error);
        }
      }
    }

    assertEquals(1, successCount);
    assertEquals(1, invalidTransitionCount);
    Payment reloaded = paymentLifecycleService.getPayment(payment.id());
    assertEquals(3, reloaded.stateHistory().size());
    assertEquals(3L, historyCount(payment.id()));
  }

  private Throwable attemptTransition(
      CountDownLatch startGate, UUID paymentId, PaymentStatus targetStatus) {
    try {
      startGate.await(5, TimeUnit.SECONDS);
      paymentLifecycleService.transitionPayment(
          paymentId, targetStatus, "Concurrent callback " + targetStatus);
      return null;
    } catch (Throwable ex) {
      return ex;
    }
  }

  private Payment createDefaultPayment() {
    return paymentLifecycleService.createPayment(
        reference(),
        idempotencyKey(),
        new BigDecimal("100.00"),
        new BigDecimal("2.50"),
        BigDecimal.ZERO);
  }

  private long paymentCountByIdempotencyKey(String idempotencyKey) {
    Long count =
        jdbcTemplate.queryForObject(
            "select count(*) from payments where idempotency_key = ?", Long.class, idempotencyKey);
    return count == null ? 0 : count;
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

  private String idempotencyKey() {
    return "idem-" + UUID.randomUUID();
  }
}
