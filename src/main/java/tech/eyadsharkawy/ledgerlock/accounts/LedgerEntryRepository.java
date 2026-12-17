package tech.eyadsharkawy.ledgerlock.accounts;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface LedgerEntryRepository extends JpaRepository<LedgerEntryEntity, UUID> {

  List<LedgerEntryEntity> findByPaymentReferenceOrderByCreatedAtAsc(String paymentReference);
}
