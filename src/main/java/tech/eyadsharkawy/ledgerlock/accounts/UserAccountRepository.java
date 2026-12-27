package tech.eyadsharkawy.ledgerlock.accounts;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface UserAccountRepository extends JpaRepository<UserAccountEntity, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select account from UserAccountEntity account where account.id = :userId")
  Optional<UserAccountEntity> findByIdForUpdate(@Param("userId") UUID userId);

  boolean existsByEmailIgnoreCase(String email);

  Optional<UserAccountEntity> findByEmailIgnoreCase(String email);

  boolean existsByPhoneNumber(String phoneNumber);

  boolean existsByRoleAndEmailIsNotNullAndPasswordHashIsNotNull(AccountRole role);

  @Query(
      """
      select account from UserAccountEntity account
      where (:role is null or account.role = :role)
        and (
          :query = ''
          or lower(coalesce(account.fullName, '')) like lower(concat('%', :query, '%'))
          or lower(coalesce(account.email, '')) like lower(concat('%', :query, '%'))
          or lower(coalesce(account.phoneNumber, '')) like lower(concat('%', :query, '%'))
          or lower(cast(account.id as string)) like lower(concat('%', :query, '%'))
        )
      order by account.createdAt desc, account.id asc
      """)
  Page<UserAccountEntity> searchAccounts(
      @Param("query") String query, @Param("role") AccountRole role, Pageable pageable);

  @Query(
      """
      select account.id from UserAccountEntity account
      where :query <> ''
        and (
          lower(coalesce(account.fullName, '')) like lower(concat('%', :query, '%'))
          or lower(coalesce(account.email, '')) like lower(concat('%', :query, '%'))
          or lower(coalesce(account.phoneNumber, '')) like lower(concat('%', :query, '%'))
          or lower(cast(account.id as string)) like lower(concat('%', :query, '%'))
        )
      order by account.createdAt desc, account.id asc
      """)
  List<UUID> findAccountIdsMatching(@Param("query") String query, Pageable pageable);
}
