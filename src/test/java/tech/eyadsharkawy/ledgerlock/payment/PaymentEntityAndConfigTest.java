package tech.eyadsharkawy.ledgerlock.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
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
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import tech.eyadsharkawy.ledgerlock.payment.domain.IdempotencyKeyConflictException;
import tech.eyadsharkawy.ledgerlock.payment.domain.InvalidPaymentTransitionException;
import tech.eyadsharkawy.ledgerlock.payment.domain.Payment;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentAmounts;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentRetryState;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStateTransition;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;

class PaymentEntityAndConfigTest {

  private static final Instant NOW = Instant.parse("2026-12-16T12:00:00Z");
  private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  @Test
  void validatesLifecyclePropertiesAndRetryDelayLookup() {
    Duration tenSeconds = Duration.ofSeconds(10);
    List<Duration> emptyDelays = List.of();
    List<Duration> oneMinuteDelays = List.of(Duration.ofMinutes(1));
    List<Duration> zeroDelays = List.of(Duration.ZERO);
    PaymentLifecycleProperties properties =
        new PaymentLifecycleProperties(
            tenSeconds,
            3,
            List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15)));

    assertEquals(tenSeconds, properties.billerTimeout());
    assertEquals(Duration.ofMinutes(1), properties.retryDelayForAttempt(0));
    assertEquals(Duration.ofMinutes(5), properties.retryDelayForAttempt(1));
    assertEquals(Duration.ofMinutes(15), properties.retryDelayForAttempt(2));

    assertThrows(IllegalArgumentException.class, () -> properties.retryDelayForAttempt(-1));
    assertThrows(IllegalArgumentException.class, () -> properties.retryDelayForAttempt(3));
    assertThrows(
        IllegalArgumentException.class,
        () -> new PaymentLifecycleProperties(Duration.ZERO, 0, emptyDelays));
    assertThrows(
        IllegalArgumentException.class,
        () -> new PaymentLifecycleProperties(tenSeconds, -1, emptyDelays));
    assertThrows(
        IllegalArgumentException.class,
        () -> new PaymentLifecycleProperties(tenSeconds, 2, oneMinuteDelays));
    assertThrows(
        IllegalArgumentException.class,
        () -> new PaymentLifecycleProperties(tenSeconds, 1, zeroDelays));
  }

  @Test
  void entityStartsWithNullVersionAndEnforcesHistoryAndIdentityInvariants() {
    Payment payment = newPayment();
    PaymentEntity entity = PaymentEntity.from(payment, FIXED_CLOCK);

    assertNull(entity.version());
    assertEquals(payment.paymentReference(), entity.paymentReference());

    payment.transitionTo(PaymentStatus.FUNDS_HELD, "Funds held");
    entity.updateFrom(payment, FIXED_CLOCK);
    assertEquals(1, entity.toDomain(FIXED_CLOCK).stateHistory().size());

    PaymentAmounts standardAmounts =
        new PaymentAmounts(BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ZERO);
    Payment differentId =
        new Payment(
            UUID.randomUUID(),
            payment.paymentReference(),
            payment.idempotencyKey(),
            standardAmounts,
            FIXED_CLOCK);
    assertThrows(IllegalArgumentException.class, () -> entity.updateFrom(differentId, FIXED_CLOCK));

    Payment differentReference =
        new Payment(
            payment.id(), "LL-OTHER", payment.idempotencyKey(), standardAmounts, FIXED_CLOCK);
    assertThrows(
        IllegalArgumentException.class, () -> entity.updateFrom(differentReference, FIXED_CLOCK));

    Payment differentKey =
        new Payment(
            payment.id(), payment.paymentReference(), "idem-other", standardAmounts, FIXED_CLOCK);
    assertThrows(
        IllegalArgumentException.class, () -> entity.updateFrom(differentKey, FIXED_CLOCK));

    PaymentAmounts paymentAmounts =
        new PaymentAmounts(payment.billAmount(), payment.serviceFee(), payment.agentCommission());
    Payment shortened =
        Payment.restore(
            payment.id(),
            payment.paymentReference(),
            payment.idempotencyKey(),
            paymentAmounts,
            PaymentRetryState.initial(),
            List.of(),
            FIXED_CLOCK);
    assertThrows(IllegalArgumentException.class, () -> entity.updateFrom(shortened, FIXED_CLOCK));

    Payment modifiedHistory =
        Payment.restore(
            payment.id(),
            payment.paymentReference(),
            payment.idempotencyKey(),
            paymentAmounts,
            PaymentRetryState.initial(),
            List.of(
                new PaymentStateTransition(
                    PaymentStatus.INITIATED, PaymentStatus.REJECTED, "Tampered", NOW)),
            FIXED_CLOCK);
    assertThrows(
        IllegalArgumentException.class, () -> entity.updateFrom(modifiedHistory, FIXED_CLOCK));

    ReflectionTestUtils.setField(entity, "status", PaymentStatus.COMPLETED);
    assertThrows(IllegalStateException.class, () -> entity.toDomain(FIXED_CLOCK));
  }

  @Test
  void serviceHandlesIdempotencyRetriesLookupsAndCleansMdc() {
    PaymentRepository repository = mock(PaymentRepository.class);
    PaymentLifecycleProperties properties =
        new PaymentLifecycleProperties(
            Duration.ofSeconds(10),
            3,
            List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15)));
    PaymentLifecycleService service =
        new PaymentLifecycleService(repository, properties, FIXED_CLOCK, mock(JdbcTemplate.class));

    assertThrows(
        NullPointerException.class,
        () -> service.createPayment("LL-1", null, BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ZERO));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            service.createPayment("LL-1", "   ", BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ZERO));

    Payment existing = newPayment();
    PaymentEntity existingEntity = PaymentEntity.from(existing, FIXED_CLOCK);
    when(repository.findByIdempotencyKey(existing.idempotencyKey()))
        .thenReturn(Optional.of(existingEntity));

    Payment idempotentResult =
        service.createPayment(
            existing.paymentReference(),
            existing.idempotencyKey(),
            existing.billAmount(),
            existing.serviceFee(),
            existing.agentCommission());
    assertEquals(existing.id(), idempotentResult.id());

    assertThrows(
        IdempotencyKeyConflictException.class,
        () ->
            service.createPayment(
                "LL-DIFFERENT",
                existing.idempotencyKey(),
                existing.billAmount(),
                existing.serviceFee(),
                existing.agentCommission()));
    verify(repository, never()).save(any());

    UUID unknownId = UUID.randomUUID();
    when(repository.findById(unknownId)).thenReturn(Optional.empty());
    assertThrows(NoSuchElementException.class, () -> service.getPayment(unknownId));

    when(repository.findByPaymentReference("LL-MISSING")).thenReturn(Optional.empty());
    assertThrows(NoSuchElementException.class, () -> service.getPaymentByReference("LL-MISSING"));

    UUID existingId = existing.id();
    when(repository.findByIdForUpdate(existingId)).thenReturn(Optional.of(existingEntity));
    MDC.put("paymentReference", "outer-ref");
    try {
      assertThrows(
          InvalidPaymentTransitionException.class,
          () -> service.transitionPayment(existingId, PaymentStatus.COMPLETED, "Invalid jump"));
      assertEquals("outer-ref", MDC.get("paymentReference"));
    } finally {
      MDC.clear();
    }
  }

  private static Payment newPayment() {
    return new Payment(
        UUID.randomUUID(),
        "LL-" + UUID.randomUUID(),
        "idem-" + UUID.randomUUID(),
        new PaymentAmounts(new BigDecimal("50.00"), new BigDecimal("2.50"), BigDecimal.ZERO),
        FIXED_CLOCK);
  }
}
