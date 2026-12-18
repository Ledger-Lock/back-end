package tech.eyadsharkawy.ledgerlock.accounts;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import tech.eyadsharkawy.ledgerlock.accounts.domain.LedgerEntryType;

interface LedgerEntryRepository extends JpaRepository<LedgerEntryEntity, UUID> {

  List<LedgerEntryEntity> findByWalletIdOrderByCreatedAtAscIdAsc(UUID walletId);

  Optional<LedgerEntryEntity> findByWalletIdAndPaymentReferenceAndType(
      UUID walletId, String paymentReference, LedgerEntryType type);

  boolean existsByWalletIdAndPaymentReferenceAndType(
      UUID walletId, String paymentReference, LedgerEntryType type);

  List<LedgerEntryEntity> findByWalletIdAndPaymentReference(UUID walletId, String paymentReference);

  List<LedgerEntryEntity> findByPaymentReferenceOrderByCreatedAtAsc(String paymentReference);
}
