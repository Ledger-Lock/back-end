package tech.eyadsharkawy.ledgerlock.audit;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface AuditLogRepository extends JpaRepository<AuditLogEntity, UUID> {}
