package tech.eyadsharkawy.ledgerlock.accounts;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface CommissionRecoveryRepository extends JpaRepository<CommissionRecoveryEntity, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      "select recovery from CommissionRecoveryEntity recovery "
          + "where recovery.agentUserId = :agentId and recovery.remainingAmount > 0 "
          + "order by recovery.createdAt asc")
  List<CommissionRecoveryEntity> findOpenForAgentForUpdate(@Param("agentId") UUID agentId);
}
