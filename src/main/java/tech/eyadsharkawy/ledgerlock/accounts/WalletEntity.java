package tech.eyadsharkawy.ledgerlock.accounts;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import tech.eyadsharkawy.ledgerlock.accounts.domain.Wallet;

@Entity
@Table(name = "wallets")
class WalletEntity {

  @Id private UUID id;

  @Column(name = "user_id", nullable = false, unique = true)
  private UUID userId;

  @Column(nullable = false, length = 3)
  private String currency = "EGP";

  @Column(name = "available_balance", nullable = false, precision = 19, scale = 2)
  private BigDecimal availableBalance;

  @Column(name = "held_balance", nullable = false, precision = 19, scale = 2)
  private BigDecimal heldBalance;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Version private Long version;

  protected WalletEntity() {}

  static WalletEntity create(UUID id, UUID userId, Clock clock) {
    WalletEntity entity = new WalletEntity();
    entity.id = id;
    entity.userId = userId;
    entity.availableBalance = BigDecimal.ZERO.setScale(2);
    entity.heldBalance = BigDecimal.ZERO.setScale(2);
    entity.updatedAt = Instant.now(clock);
    return entity;
  }

  UUID id() {
    return id;
  }

  UUID userId() {
    return userId;
  }

  Wallet toDomain() {
    return Wallet.restore(id, availableBalance, heldBalance);
  }

  void apply(Wallet wallet, Clock clock) {
    if (!id.equals(wallet.id())) {
      throw new IllegalArgumentException("Wallet identity cannot be changed");
    }
    availableBalance = wallet.availableBalance();
    heldBalance = wallet.heldBalance();
    updatedAt = Instant.now(clock);
  }

  WalletSnapshot toSnapshot() {
    return new WalletSnapshot(id, userId, currency, availableBalance, heldBalance);
  }
}
