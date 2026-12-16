package tech.eyadsharkawy.ledgerlock.payment;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.time.Clock;
import java.time.Duration;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.eyadsharkawy.ledgerlock.payment.domain.IdempotencyKeyConflictException;
import tech.eyadsharkawy.ledgerlock.payment.domain.Payment;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentAmounts;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;

/** Application service for creating payments and enforcing persisted lifecycle transitions. */
@Service
public class PaymentLifecycleService {

  private static final Logger log = LoggerFactory.getLogger(PaymentLifecycleService.class);
  private static final String MDC_PAYMENT_REFERENCE = "paymentReference";
  private static final String PAYMENT_NOT_FOUND_PREFIX = "Payment not found: ";

  private final PaymentRepository paymentRepository;
  private final JdbcTemplate jdbcTemplate;
  private final PaymentLifecycleProperties properties;
  private final Clock clock;

  PaymentLifecycleService(
      PaymentRepository paymentRepository,
      PaymentLifecycleProperties properties,
      Clock clock,
      JdbcTemplate jdbcTemplate) {
    this.paymentRepository = paymentRepository;
    this.jdbcTemplate = jdbcTemplate;
    this.properties = properties;
    this.clock = clock;
  }

  /**
   * Creates and persists a payment in the initial {@link PaymentStatus#INITIATED} state, or returns
   * the existing payment when {@code idempotencyKey} has already been processed.
   */
  @Transactional
  public Payment createPayment(
      String paymentReference,
      String idempotencyKey,
      BigDecimal billAmount,
      BigDecimal serviceFee,
      BigDecimal agentCommission) {
    Payment candidate =
        new Payment(
            UUID.randomUUID(),
            paymentReference,
            idempotencyKey,
            new PaymentAmounts(billAmount, serviceFee, agentCommission),
            clock);
    return withPaymentReferenceMdc(
        candidate.paymentReference(),
        () -> {
          lockIdempotencyKey(candidate.idempotencyKey());
          Optional<PaymentEntity> existing =
              paymentRepository.findByIdempotencyKey(candidate.idempotencyKey());
          if (existing.isPresent()) {
            PaymentEntity existingEntity = existing.get();
            if (!existingEntity.matchesRequest(candidate)) {
              throw new IdempotencyKeyConflictException();
            }
            Payment payment = existingEntity.toDomain(clock);
            log.info(
                "Returning idempotent payment {} in status {}",
                payment.paymentReference(),
                payment.status());
            return payment;
          }

          Payment saved =
              paymentRepository.save(PaymentEntity.from(candidate, clock)).toDomain(clock);
          log.info("Created payment {} in status {}", saved.paymentReference(), saved.status());
          return saved;
        });
  }

  private void lockIdempotencyKey(String idempotencyKey) {
    jdbcTemplate.execute(
        (ConnectionCallback<Void>)
            connection -> {
              try (PreparedStatement statement =
                  connection.prepareStatement(
                      "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))")) {
                statement.setString(1, idempotencyKey);
                statement.execute();
              }
              return null;
            });
  }

  /** Applies and persists one valid lifecycle transition under a pessimistic row lock. */
  @Transactional
  public Payment transitionPayment(UUID paymentId, PaymentStatus targetStatus, String reason) {
    PaymentEntity entity =
        paymentRepository
            .findByIdForUpdate(paymentId)
            .orElseThrow(() -> new NoSuchElementException(PAYMENT_NOT_FOUND_PREFIX + paymentId));

    return withPaymentReferenceMdc(
        entity.paymentReference(),
        () -> {
          Payment payment = entity.toDomain(clock);
          if (targetStatus == PaymentStatus.UNKNOWN) {
            Duration nextDelay = resolveUnknownRetryDelay(payment);
            payment.transitionTo(targetStatus, reason, properties.unknownMaxRetries(), nextDelay);
          } else {
            payment.transitionTo(targetStatus, reason);
          }
          entity.updateFrom(payment, clock);
          Payment saved = paymentRepository.save(entity).toDomain(clock);
          log.info(
              "Transitioned payment {} to {} (retryCount={})",
              saved.paymentReference(),
              saved.status(),
              saved.retryCount());
          return saved;
        });
  }

  /** Returns a payment and its complete persisted transition history by ID. */
  @Transactional(readOnly = true)
  public Payment getPayment(UUID paymentId) {
    PaymentEntity entity =
        paymentRepository
            .findById(paymentId)
            .orElseThrow(() -> new NoSuchElementException(PAYMENT_NOT_FOUND_PREFIX + paymentId));
    return entity.toDomain(clock);
  }

  /** Returns a payment and its complete persisted transition history by unique reference. */
  @Transactional(readOnly = true)
  public Payment getPaymentByReference(String paymentReference) {
    PaymentEntity entity =
        paymentRepository
            .findByPaymentReference(paymentReference)
            .orElseThrow(
                () -> new NoSuchElementException(PAYMENT_NOT_FOUND_PREFIX + paymentReference));
    return entity.toDomain(clock);
  }

  private Duration resolveUnknownRetryDelay(Payment payment) {
    int maxRetries = properties.unknownMaxRetries();
    if (payment.status() == PaymentStatus.SENT_TO_BILLER) {
      return maxRetries > 0 ? properties.retryDelayForAttempt(0) : null;
    }
    int nextAttempt = payment.retryCount() + 1;
    return nextAttempt < maxRetries ? properties.retryDelayForAttempt(nextAttempt) : null;
  }

  private static Payment withPaymentReferenceMdc(
      String paymentReference, Supplier<Payment> action) {
    String previous = MDC.get(MDC_PAYMENT_REFERENCE);
    MDC.put(MDC_PAYMENT_REFERENCE, paymentReference);
    try {
      return action.get();
    } finally {
      if (previous == null) {
        MDC.remove(MDC_PAYMENT_REFERENCE);
      } else {
        MDC.put(MDC_PAYMENT_REFERENCE, previous);
      }
    }
  }
}
