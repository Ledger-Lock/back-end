package tech.eyadsharkawy.ledgerlock.accounts;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;

@Entity
@Table(name = "users")
class UserAccountEntity {

  @Id private UUID id;

  @Column(unique = true, length = 255)
  private String email;

  @Column(name = "phone_number", unique = true, length = 32)
  private String phoneNumber;

  @Column(name = "full_name", length = 255)
  private String fullName;

  @Column(name = "password_hash", length = 255)
  private String passwordHash;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private AccountRole role;

  @Enumerated(EnumType.STRING)
  @Column(name = "verification_level", nullable = false, length = 16)
  private VerificationLevel verificationLevel;

  @Column(nullable = false)
  private boolean active = true;

  @Column(name = "manually_blocked", nullable = false)
  private boolean manuallyBlocked;

  @Column(name = "velocity_blocked_until")
  private Instant velocityBlockedUntil;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected UserAccountEntity() {}

  static UserAccountEntity create(
      UUID id, AccountRole role, VerificationLevel verificationLevel, Instant createdAt) {
    UserAccountEntity entity = new UserAccountEntity();
    entity.id = id;
    entity.role = role;
    entity.verificationLevel = verificationLevel;
    entity.createdAt = createdAt;
    return entity;
  }

  record Credentials(String fullName, String email, String phoneNumber, String passwordHash) {}

  static UserAccountEntity createCustomer(
      UUID id,
      String fullName,
      String email,
      String phoneNumber,
      String passwordHash,
      Instant createdAt) {
    return createWithCredentials(
        id,
        AccountRole.CUSTOMER,
        VerificationLevel.BASIC,
        new Credentials(fullName, email, phoneNumber, passwordHash),
        createdAt);
  }

  static UserAccountEntity createWithCredentials(
      UUID id,
      AccountRole role,
      VerificationLevel verificationLevel,
      Credentials credentials,
      Instant createdAt) {
    UserAccountEntity entity = create(id, role, verificationLevel, createdAt);
    entity.fullName = credentials.fullName();
    entity.email = credentials.email();
    entity.phoneNumber = credentials.phoneNumber();
    entity.passwordHash = credentials.passwordHash();
    return entity;
  }

  UUID id() {
    return id;
  }

  AccountProfile toProfile() {
    return new AccountProfile(
        id, role, verificationLevel, active, manuallyBlocked, velocityBlockedUntil);
  }

  AccountDetails toAccountDetails() {
    return new AccountDetails(
        id,
        role,
        verificationLevel,
        active,
        manuallyBlocked,
        velocityBlockedUntil,
        fullName,
        email,
        phoneNumber);
  }

  void setManualBlock(boolean blocked) {
    manuallyBlocked = blocked;
  }

  void activate() {
    active = true;
  }

  void deactivate() {
    active = false;
  }

  void upgradeVerification() {
    if (verificationLevel == VerificationLevel.VERIFIED) {
      throw new IllegalStateException("Account is already VERIFIED");
    }
    verificationLevel = VerificationLevel.VERIFIED;
  }

  boolean matchesPassword(String rawPassword, PasswordEncoder passwordEncoder) {
    return passwordHash != null && passwordEncoder.matches(rawPassword, passwordHash);
  }

  void blockUntil(Instant blockedUntil) {
    if (velocityBlockedUntil == null || velocityBlockedUntil.isBefore(blockedUntil)) {
      velocityBlockedUntil = blockedUntil;
    }
  }
}
