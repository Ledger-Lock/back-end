package tech.eyadsharkawy.ledgerlock.payment;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.eyadsharkawy.ledgerlock.fees.FeeBreakdown;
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
  private final PaymentLifecycleProperties properties;
  private final Clock clock;

  PaymentLifecycleService(
      PaymentRepository paymentRepository, PaymentLifecycleProperties properties, Clock clock) {
    this.paymentRepository = paymentRepository;
    this.properties = properties;
    this.clock = clock;
  }

  /**
   * Creates and persists a payment in the initial {@link PaymentStatus#INITIATED} state, or returns
   * the stored original payment for an identical retry of {@code idempotencyKey}. Reusing {@code
   * idempotencyKey} with different payment amounts throws {@link IdempotencyKeyConflictException}.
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
    return createOrReplay(candidate, entity -> {});
  }

  @Transactional
  Payment createPayment(PaymentRequest request, UUID serviceId, FeeBreakdown fee) {
    Payment candidate =
        new Payment(
            UUID.randomUUID(),
            request.paymentReference(),
            request.idempotencyKey(),
            new PaymentAmounts(fee.billAmount(), fee.serviceFee(), fee.agentCommission()),
            clock);
    return createOrReplay(
        candidate,
        entity ->
            entity.assignExecutionMetadata(
                request.payerUserId(),
                request.initiatedByUserId(),
                serviceId,
                request.customerIdentifier()));
  }

  private Payment createOrReplay(Payment candidate, Consumer<PaymentEntity> metadataApplier) {
    paymentRepository.lockIdempotencyKey(candidate.idempotencyKey());
    Optional<PaymentEntity> existing =
        paymentRepository.findByIdempotencyKey(candidate.idempotencyKey());
    if (existing.isPresent()) {
      PaymentEntity existingEntity = existing.get();
      return withPaymentReferenceMdc(
          existingEntity.paymentReference(),
          () -> {
            if (!existingEntity.matchesRequest(candidate)) {
              throw new IdempotencyKeyConflictException();
            }
            Payment payment = existingEntity.toDomain(clock);
            log.info(
                "Returning idempotent payment {} in status {}",
                payment.paymentReference(),
                payment.status());
            return payment;
          });
    }

    return withPaymentReferenceMdc(
        candidate.paymentReference(),
        () -> {
          PaymentEntity entity = PaymentEntity.from(candidate, clock);
          metadataApplier.accept(entity);
          Payment saved = paymentRepository.save(entity).toDomain(clock);
          log.info("Created payment {} in status {}", saved.paymentReference(), saved.status());
          return saved;
        });
  }

  @Transactional
  Payment persistNewPayment(Payment payment, PaymentRequest request, UUID serviceId) {
    return withPaymentReferenceMdc(
        payment.paymentReference(),
        () -> {
          PaymentEntity entity = PaymentEntity.from(payment, clock);
          entity.assignExecutionMetadata(
              request.payerUserId(),
              request.initiatedByUserId(),
              serviceId,
              request.customerIdentifier());
          Payment saved = paymentRepository.save(entity).toDomain(clock);
          log.info("Created payment {} in status {}", saved.paymentReference(), saved.status());
          return saved;
        });
  }

  @Transactional
  LockedCompletionOutcome completePayment(
      UUID paymentId,
      String billerTransactionId,
      String reason,
      Predicate<Payment> isAlreadyCompleted,
      Consumer<Payment> authorizationCheck) {
    PaymentEntity entity = requireEntityForUpdate(paymentId);
    Payment current = entity.toDomain(clock);
    authorizationCheck.accept(current);
    if (isAlreadyCompleted.test(current)) {
      return new LockedCompletionOutcome(current, true);
    }
    Payment saved =
        withPaymentReferenceMdc(
            entity.paymentReference(),
            () -> {
              if (billerTransactionId != null && !billerTransactionId.isBlank()) {
                current.assignBillerTransactionId(billerTransactionId);
              }
              current.transitionTo(PaymentStatus.COMPLETED, reason);
              entity.updateFrom(current, clock);
              Payment updated = paymentRepository.save(entity).toDomain(clock);
              log.info(
                  "Transitioned payment {} to {} (retryCount={})",
                  updated.paymentReference(),
                  updated.status(),
                  updated.retryCount());
              return updated;
            });
    return new LockedCompletionOutcome(saved, false);
  }

  record LockedCompletionOutcome(Payment payment, boolean alreadyCompleted) {}

  /**
   * Locks an idempotency key and returns its stored payment when one exists. The lock remains held
   * until the caller's surrounding transaction completes.
   */
  @Transactional
  public Optional<Payment> findByIdempotencyKey(String idempotencyKey) {
    Objects.requireNonNull(idempotencyKey, "idempotencyKey must not be null");
    paymentRepository.lockIdempotencyKey(idempotencyKey);
    return paymentRepository
        .findByIdempotencyKey(idempotencyKey)
        .map(entity -> entity.toDomain(clock));
  }

  /** Returns a payment after acquiring its row lock for a multi-step financial operation. */
  @Transactional
  public Payment getPaymentForUpdate(UUID paymentId) {
    return requireEntityForUpdate(paymentId).toDomain(clock);
  }

  /** Applies and persists one valid lifecycle transition under a pessimistic row lock. */
  @Transactional
  public Payment transitionPayment(UUID paymentId, PaymentStatus targetStatus, String reason) {
    PaymentEntity entity = requireEntityForUpdate(paymentId);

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

  /** Returns a payment by unique reference when present. */
  @Transactional(readOnly = true)
  public Optional<Payment> findByPaymentReference(String paymentReference) {
    if (paymentReference == null || paymentReference.isBlank()) {
      return Optional.empty();
    }
    return paymentRepository.findByPaymentReference(paymentReference).map(e -> e.toDomain(clock));
  }

  /** Persists the external biller transaction reference on an existing payment. */
  @Transactional
  public Payment recordBillerTransactionId(UUID paymentId, String billerTransactionId) {
    PaymentEntity entity = requireEntityForUpdate(paymentId);
    if (billerTransactionId == null || billerTransactionId.isBlank()) {
      return entity.toDomain(clock);
    }
    Payment payment = entity.toDomain(clock);
    payment.assignBillerTransactionId(billerTransactionId);
    entity.updateFrom(payment, clock);
    return paymentRepository.save(entity).toDomain(clock);
  }

  private PaymentEntity requireEntityForUpdate(UUID paymentId) {
    return paymentRepository
        .findByIdForUpdate(paymentId)
        .orElseThrow(() -> new NoSuchElementException(PAYMENT_NOT_FOUND_PREFIX + paymentId));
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
