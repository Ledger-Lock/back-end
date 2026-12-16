package tech.eyadsharkawy.ledgerlock.payment.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Domain aggregate that enforces legal payment state transitions. */
public class Payment {

  private final UUID id;
  private final String paymentReference;
  private final Clock clock;
  private final List<PaymentStateTransition> stateHistory = new ArrayList<>();
  private PaymentStatus status = PaymentStatus.INITIATED;

  /** Creates a payment in the initial state with a stable reference and time source. */
  public Payment(UUID id, String paymentReference, Clock clock) {
    this.id = Objects.requireNonNull(id, "id must not be null");
    this.paymentReference =
        Objects.requireNonNull(paymentReference, "paymentReference must not be null");
    if (paymentReference.isBlank()) {
      throw new IllegalArgumentException("paymentReference must not be blank");
    }
    this.clock = Objects.requireNonNull(clock, "clock must not be null");
  }

  public UUID id() {
    return id;
  }

  public String paymentReference() {
    return paymentReference;
  }

  public PaymentStatus status() {
    return status;
  }

  public List<PaymentStateTransition> stateHistory() {
    return List.copyOf(stateHistory);
  }

  /** Restores a payment by replaying its persisted transition history. */
  public static Payment restore(
      UUID id, String paymentReference, List<PaymentStateTransition> history, Clock clock) {
    Objects.requireNonNull(history, "history must not be null");
    Payment payment = new Payment(id, paymentReference, clock);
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
    return payment;
  }

  /** Moves the payment to a valid next state and records why and when it happened. */
  public void transitionTo(PaymentStatus target, String reason) {
    Objects.requireNonNull(target, "target status must not be null");
    Objects.requireNonNull(reason, "reason must not be null");
    if (reason.isBlank()) {
      throw new IllegalArgumentException("reason must not be blank");
    }
    if (reason.length() > 500) {
      throw new IllegalArgumentException("reason must not exceed 500 characters");
    }
    if (!status.canTransitionTo(target)) {
      throw new InvalidPaymentTransitionException(status, target);
    }

    stateHistory.add(new PaymentStateTransition(status, target, reason, Instant.now(clock)));
    status = target;
  }
}
