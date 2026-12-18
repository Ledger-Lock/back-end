package tech.eyadsharkawy.ledgerlock.accounts;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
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
}
