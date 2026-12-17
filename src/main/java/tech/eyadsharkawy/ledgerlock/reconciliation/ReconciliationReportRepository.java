package tech.eyadsharkawy.ledgerlock.reconciliation;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ReconciliationReportRepository extends JpaRepository<ReconciliationReportEntity, UUID> {

  List<ReconciliationReportEntity> findAllByOrderByCreatedAtDesc();

  List<ReconciliationReportEntity> findByBillerCodeOrderByCreatedAtDesc(String billerCode);

  List<ReconciliationReportEntity> findByBillerCodeAndSettlementDateOrderByCreatedAtDesc(
      String billerCode, LocalDate settlementDate);
}
