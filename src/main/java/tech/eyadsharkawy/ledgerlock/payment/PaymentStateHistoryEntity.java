package tech.eyadsharkawy.ledgerlock.payment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.springframework.data.domain.Persistable;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStateTransition;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;

@Entity
@Immutable
@Table(name = "payment_state_history")
class PaymentStateHistoryEntity implements Persistable<UUID> {

  @Id private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "payment_id", nullable = false, updatable = false)
  private PaymentEntity payment;

  @Enumerated(EnumType.STRING)
  @Column(name = "from_status", nullable = false, length = 32, updatable = false)
  private PaymentStatus fromStatus;

  @Enumerated(EnumType.STRING)
  @Column(name = "to_status", nullable = false, length = 32, updatable = false)
  private PaymentStatus toStatus;

  @Column(nullable = false, updatable = false, length = 500)
  private String reason;

  @Column(name = "transitioned_at", nullable = false, updatable = false)
  private Instant transitionedAt;

  @Column(name = "sequence_number", nullable = false, updatable = false)
  private int sequenceNumber;

  @Transient private boolean isNew = false;

  protected PaymentStateHistoryEntity() {}

  static PaymentStateHistoryEntity from(
      PaymentEntity payment, PaymentStateTransition transition, int sequenceNumber) {
    PaymentStateHistoryEntity entity = new PaymentStateHistoryEntity();
    entity.id = UUID.randomUUID();
    entity.payment = payment;
    entity.fromStatus = transition.fromStatus();
    entity.toStatus = transition.toStatus();
    entity.reason = transition.reason();
    entity.transitionedAt = transition.transitionedAt();
    entity.sequenceNumber = sequenceNumber;
    entity.isNew = true;
    return entity;
  }

  @Override
  public UUID getId() {
    return id;
  }

  @Override
  public boolean isNew() {
    return isNew;
  }

  @PostLoad
  @PostPersist
  void markNotNew() {
    this.isNew = false;
  }

  PaymentStateTransition toDomain() {
    return new PaymentStateTransition(fromStatus, toStatus, reason, transitionedAt);
  }
}
