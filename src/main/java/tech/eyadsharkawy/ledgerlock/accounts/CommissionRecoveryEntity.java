package tech.eyadsharkawy.ledgerlock.accounts;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "agent_commission_recoveries")
class CommissionRecoveryEntity {

  @Id private UUID id;

  @Column(name = "agent_user_id", nullable = false, updatable = false)
  private UUID agentUserId;

  @Column(name = "payment_reference", nullable = false, unique = true, updatable = false)
  private String paymentReference;

  @Column(name = "original_amount", nullable = false, precision = 19, scale = 2, updatable = false)
  private BigDecimal originalAmount;

  @Column(name = "remaining_amount", nullable = false, precision = 19, scale = 2)
  private BigDecimal remainingAmount;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected CommissionRecoveryEntity() {}

  static CommissionRecoveryEntity create(
      UUID agentUserId, String paymentReference, BigDecimal amount, Instant now) {
    CommissionRecoveryEntity entity = new CommissionRecoveryEntity();
    entity.id = UUID.randomUUID();
    entity.agentUserId = agentUserId;
    entity.paymentReference = paymentReference;
    entity.originalAmount = amount;
    entity.remainingAmount = amount;
    entity.createdAt = now;
    entity.updatedAt = now;
    return entity;
  }

  BigDecimal applyRecovery(BigDecimal amount, Instant now) {
    BigDecimal applied = remainingAmount.min(amount);
    remainingAmount = remainingAmount.subtract(applied);
    updatedAt = now;
    return applied;
  }

  BigDecimal remainingAmount() {
    return remainingAmount;
  }
}
