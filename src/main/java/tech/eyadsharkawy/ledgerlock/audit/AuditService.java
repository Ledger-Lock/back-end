package tech.eyadsharkawy.ledgerlock.audit;

/** Public audit-module interface for immutable records of security and money movements. */
public interface AuditService {

  /** Appends an immutable audit log row attributed to the current security-context actor. */
  void record(String action, String entityType, String entityId, String reason);
}
