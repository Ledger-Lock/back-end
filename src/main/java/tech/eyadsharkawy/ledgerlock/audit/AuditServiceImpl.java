package tech.eyadsharkawy.ledgerlock.audit;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;

@Service
class AuditServiceImpl implements AuditService {

  private final AuditLogRepository auditLogRepository;
  private final SecurityActorProvider actorProvider;
  private final Clock clock;

  AuditServiceImpl(
      AuditLogRepository auditLogRepository, SecurityActorProvider actorProvider, Clock clock) {
    this.auditLogRepository = auditLogRepository;
    this.actorProvider = actorProvider;
    this.clock = clock;
  }

  @Override
  @Transactional(propagation = Propagation.MANDATORY)
  public void record(String action, String entityType, String entityId, String reason) {
    requireText(action, "action");
    requireText(entityType, "entityType");
    requireText(entityId, "entityId");
    requireText(reason, "reason");
    auditLogRepository.save(
        AuditLogEntity.create(
            actorProvider.requireActorId(),
            action,
            entityType,
            entityId,
            reason,
            Instant.now(clock)));
  }

  private static void requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
  }
}
