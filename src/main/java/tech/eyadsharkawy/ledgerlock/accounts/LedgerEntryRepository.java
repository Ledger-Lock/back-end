package tech.eyadsharkawy.ledgerlock.accounts;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tech.eyadsharkawy.ledgerlock.accounts.domain.LedgerEntryType;

interface LedgerEntryRepository extends JpaRepository<LedgerEntryEntity, UUID> {

  List<LedgerEntryEntity> findByWalletIdOrderByCreatedAtAscIdAsc(UUID walletId);

  Page<LedgerEntryEntity> findByWalletId(UUID walletId, Pageable pageable);

  Page<LedgerEntryEntity> findByWalletIdAndType(
      UUID walletId, LedgerEntryType type, Pageable pageable);

  @Query(
      """
      select entry from LedgerEntryEntity entry
      where entry.walletId = :walletId
        and (:type is null or entry.type = :type)
        and (
          lower(coalesce(entry.paymentReference, '')) like lower(concat('%', :query, '%'))
          or lower(coalesce(entry.reason, '')) like lower(concat('%', :query, '%'))
          or lower(cast(entry.type as string)) like lower(concat('%', :query, '%'))
        )
      """)
  Page<LedgerEntryEntity> searchByWalletId(
      @Param("walletId") UUID walletId,
      @Param("type") LedgerEntryType type,
      @Param("query") String query,
      Pageable pageable);

  Optional<LedgerEntryEntity> findByWalletIdAndPaymentReferenceAndType(
      UUID walletId, String paymentReference, LedgerEntryType type);

  boolean existsByWalletIdAndPaymentReferenceAndType(
      UUID walletId, String paymentReference, LedgerEntryType type);

  List<LedgerEntryEntity> findByWalletIdAndPaymentReference(UUID walletId, String paymentReference);

  List<LedgerEntryEntity> findByPaymentReferenceOrderByCreatedAtAsc(String paymentReference);
}
