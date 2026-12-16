package tech.eyadsharkawy.ledgerlock.payment;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import tech.eyadsharkawy.ledgerlock.payment.domain.Payment;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStateTransition;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;

@Entity
@Table(name = "payments")
class PaymentEntity {

  @Id private UUID id;

  @Column(name = "payment_reference", nullable = false, unique = true, length = 64)
  private String paymentReference;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 32)
  private PaymentStatus status;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Version private long version;

  @OneToMany(mappedBy = "payment", cascade = CascadeType.ALL)
  @OrderBy("sequenceNumber ASC")
  private List<PaymentStateHistoryEntity> stateHistory = new ArrayList<>();

  protected PaymentEntity() {}

  static PaymentEntity from(Payment payment) {
    PaymentEntity entity = new PaymentEntity();
    entity.id = payment.id();
    entity.paymentReference = payment.paymentReference();
    entity.status = payment.status();
    entity.createdAt = Instant.now();
    entity.updatedAt = entity.createdAt;
    entity.appendNewTransitions(payment.stateHistory());
    return entity;
  }

  Payment toDomain(Clock clock) {
    List<PaymentStateTransition> transitions =
        stateHistory.stream().map(PaymentStateHistoryEntity::toDomain).toList();
    Payment payment = Payment.restore(id, paymentReference, transitions, clock);
    if (payment.status() != status) {
      throw new IllegalStateException(
          "Persisted payment status does not match its transition history");
    }
    return payment;
  }

  void updateFrom(Payment payment) {
    if (!id.equals(payment.id()) || !paymentReference.equals(payment.paymentReference())) {
      throw new IllegalArgumentException("Payment identity cannot be changed");
    }
    status = payment.status();
    updatedAt = Instant.now();
    appendNewTransitions(payment.stateHistory());
  }

  private void appendNewTransitions(List<PaymentStateTransition> transitions) {
    if (transitions.size() < stateHistory.size()) {
      throw new IllegalArgumentException("Payment history cannot be shortened");
    }
    for (int index = 0; index < stateHistory.size(); index++) {
      if (!stateHistory.get(index).toDomain().equals(transitions.get(index))) {
        throw new IllegalArgumentException("Persisted payment history cannot be changed");
      }
    }
    for (int index = stateHistory.size(); index < transitions.size(); index++) {
      stateHistory.add(PaymentStateHistoryEntity.from(this, transitions.get(index), index + 1));
    }
  }
}
