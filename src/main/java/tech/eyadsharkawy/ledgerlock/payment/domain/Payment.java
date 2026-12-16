package tech.eyadsharkawy.ledgerlock.payment.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Domain aggregate that enforces legal payment state transitions and retry limits. */
public class Payment {

  private static final int REFERENCE_MAX_LENGTH = 64;
  private static final int IDEMPOTENCY_KEY_MAX_LENGTH = 128;
  private static final int REASON_MAX_LENGTH = 500;
  private static final int MONEY_SCALE = 2;

  private final UUID id;
  private final String paymentReference;
  private final String idempotencyKey;
  private final BigDecimal billAmount;
  private final BigDecimal serviceFee;
  private final BigDecimal totalAmount;
  private final BigDecimal agentCommission;
  private final Clock clock;
  private final List<PaymentStateTransition> stateHistory = new ArrayList<>();
  private PaymentStatus status = PaymentStatus.INITIATED;
  private int retryCount;
  private Instant nextRetryAt;

  /** Creates a new payment in the initiated state with normalized monetary amounts. */
  public Payment(
      UUID id,
      String paymentReference,
      String idempotencyKey,
      BigDecimal billAmount,
      BigDecimal serviceFee,
      BigDecimal agentCommission,
      Clock clock) {
    this.id = Objects.requireNonNull(id, "id must not be null");
    this.paymentReference = requireText(paymentReference, "paymentReference", REFERENCE_MAX_LENGTH);
    this.idempotencyKey = requireText(idempotencyKey, "idempotencyKey", IDEMPOTENCY_KEY_MAX_LENGTH);
    this.billAmount = normalizeAmount(billAmount, "billAmount");
    this.serviceFee = normalizeAmount(serviceFee, "serviceFee");
    this.totalAmount =
        this.billAmount.add(this.serviceFee).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    this.agentCommission = normalizeAmount(agentCommission, "agentCommission");
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
  }

  public UUID id() {
    return id;
  }

  public String paymentReference() {
    return paymentReference;
  }

  public String idempotencyKey() {
    return idempotencyKey;
  }

  public BigDecimal billAmount() {
    return billAmount;
  }

  public BigDecimal serviceFee() {
    return serviceFee;
  }

  public BigDecimal totalAmount() {
    return totalAmount;
  }

  public BigDecimal agentCommission() {
    return agentCommission;
  }

  public PaymentStatus status() {
    return status;
  }

  public int retryCount() {
    return retryCount;
  }

  public Instant nextRetryAt() {
    return nextRetryAt;
  }

  public List<PaymentStateTransition> stateHistory() {
    return List.copyOf(stateHistory);
  }

  /** Restores a payment by replaying its persisted transition history and retry state. */
  public static Payment restore(
      UUID id,
      String paymentReference,
      String idempotencyKey,
      BigDecimal billAmount,
      BigDecimal serviceFee,
      BigDecimal agentCommission,
      int retryCount,
      Instant nextRetryAt,
      List<PaymentStateTransition> history,
      Clock clock) {
    if (retryCount < 0) {
      throw new IllegalArgumentException("retryCount must not be negative");
    }
    Objects.requireNonNull(history, "history must not be null");
    Payment payment =
        new Payment(
            id, paymentReference, idempotencyKey, billAmount, serviceFee, agentCommission, clock);
    for (PaymentStateTransition transition : history) {
      Objects.requireNonNull(transition, "history must not contain null transitions");
      if (payment.status != transition.fromStatus()
          || !payment.status.canTransitionTo(transition.toStatus())) {
        throw new IllegalArgumentException(
            "Persisted payment history contains an invalid transition");
      }
      payment.stateHistory.add(transition);
      payment.status = transition.toStatus();
    }
    payment.retryCount = retryCount;
    payment.nextRetryAt = nextRetryAt == null ? null : nextRetryAt.truncatedTo(ChronoUnit.MICROS);
    return payment;
  }

  /** Moves the payment to a valid next state and records why and when it happened. */
  public PaymentStateTransition transitionTo(PaymentStatus target, String reason) {
    return transitionTo(target, reason, 0, null);
  }

  /**
   * Moves the payment to a valid next state while enforcing {@code UNKNOWN} retry bounds and
   * updating the next re-query schedule.
   */
  public PaymentStateTransition transitionTo(
      PaymentStatus target, String reason, int maxUnknownRetries, Duration nextRetryDelay) {
    Objects.requireNonNull(target, "target status must not be null");
    requireText(reason, "reason", REASON_MAX_LENGTH);
    if (maxUnknownRetries < 0) {
      throw new IllegalArgumentException("maxUnknownRetries must not be negative");
    }
    if (nextRetryDelay != null && (nextRetryDelay.isNegative() || nextRetryDelay.isZero())) {
      throw new IllegalArgumentException("nextRetryDelay must be positive");
    }
    if (!status.canTransitionTo(target)) {
      throw new InvalidPaymentTransitionException(status, target);
    }
    if (status == PaymentStatus.UNKNOWN && target == PaymentStatus.UNKNOWN) {
      if (retryCount >= maxUnknownRetries) {
        throw new InvalidPaymentTransitionException(
            status, target, "Maximum UNKNOWN retry count (" + maxUnknownRetries + ") exceeded");
      }
      retryCount++;
    }

    Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
    PaymentStateTransition transition = new PaymentStateTransition(status, target, reason, now);
    stateHistory.add(transition);
    status = target;
    nextRetryAt =
        target == PaymentStatus.UNKNOWN
            ? (nextRetryDelay == null ? null : now.plus(nextRetryDelay))
            : null;
    return transition;
  }

  private static String requireText(String value, String fieldName, int maxLength) {
    Objects.requireNonNull(value, fieldName + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(fieldName + " must not be blank");
    }
    if (value.length() > maxLength) {
      throw new IllegalArgumentException(
          fieldName + " must not exceed " + maxLength + " characters");
    }
    return value;
  }

  private static BigDecimal normalizeAmount(BigDecimal value, String fieldName) {
    Objects.requireNonNull(value, fieldName + " must not be null");
    if (value.compareTo(BigDecimal.ZERO) < 0) {
      throw new IllegalArgumentException(fieldName + " must not be negative");
    }
    return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
  }
}
