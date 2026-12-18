package tech.eyadsharkawy.ledgerlock.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.springframework.data.domain.Persistable;

@Entity
@Immutable
@Table(name = "audit_logs")
class AuditLogEntity implements Persistable<UUID> {

  @Id private UUID id;

  @Column(name = "actor_id", nullable = false, updatable = false)
  private UUID actorId;

  @Column(nullable = false, updatable = false, length = 64)
  private String action;

  @Column(name = "entity_type", nullable = false, updatable = false, length = 64)
  private String entityType;

  @Column(name = "entity_id", nullable = false, updatable = false, length = 128)
  private String entityId;

  @Column(nullable = false, updatable = false, length = 500)
  private String reason;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Transient private boolean isNew = false;

  protected AuditLogEntity() {}

  static AuditLogEntity create(
      UUID actorId,
      String action,
      String entityType,
      String entityId,
      String reason,
      Instant createdAt) {
    AuditLogEntity entity = new AuditLogEntity();
    entity.id = UUID.randomUUID();
    entity.actorId = actorId;
    entity.action = action;
    entity.entityType = entityType;
    entity.entityId = entityId;
    entity.reason = reason;
    entity.createdAt = createdAt;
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
}
