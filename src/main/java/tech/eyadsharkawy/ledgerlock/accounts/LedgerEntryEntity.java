package tech.eyadsharkawy.ledgerlock.accounts;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.springframework.data.domain.Persistable;
import tech.eyadsharkawy.ledgerlock.accounts.domain.LedgerEntry;
import tech.eyadsharkawy.ledgerlock.accounts.domain.LedgerEntryType;

@Entity
@Immutable
@Table(name = "ledger_entries")
class LedgerEntryEntity implements Persistable<UUID> {

  @Id private UUID id;

  @Column(name = "wallet_id", updatable = false)
  private UUID walletId;

  @Column(name = "account_code", updatable = false, length = 96)
  private String accountCode;

  @Enumerated(EnumType.STRING)
  @Column(name = "entry_type", nullable = false, updatable = false, length = 32)
  private LedgerEntryType type;

  @Column(nullable = false, precision = 19, scale = 2, updatable = false)
  private BigDecimal amount;

  @Column(name = "payment_reference", nullable = false, updatable = false, length = 64)
  private String paymentReference;

  @Column(nullable = false, updatable = false, length = 500)
  private String reason;

  @Column(name = "available_after", precision = 19, scale = 2, updatable = false)
  private BigDecimal availableAfter;

  @Column(name = "held_after", precision = 19, scale = 2, updatable = false)
  private BigDecimal heldAfter;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Transient private boolean isNew = false;

  protected LedgerEntryEntity() {}

  static LedgerEntryEntity from(LedgerEntry entry) {
    LedgerEntryEntity entity = new LedgerEntryEntity();
    entity.id = entry.id();
    entity.walletId = entry.walletId();
    entity.accountCode = entry.accountCode();
    entity.type = entry.type();
    entity.amount = entry.amount();
    entity.paymentReference = entry.paymentReference();
    entity.reason = entry.reason();
    entity.availableAfter = entry.availableAfter();
    entity.heldAfter = entry.heldAfter();
    entity.createdAt = entry.createdAt();
    entity.isNew = true;
    return entity;
  }

  @Override
  public UUID getId() {
    return id;
  }

  @Override
  public boolean isNew() {
    return isNew;
  }

  @PostLoad
  @PostPersist
  void markNotNew() {
    this.isNew = false;
  }

  LedgerEntryType type() {
    return type;
  }

  BigDecimal amount() {
    return amount;
  }

  LedgerEntry toDomain() {
    return new LedgerEntry(
        id,
        walletId,
        accountCode,
        type,
        amount,
        paymentReference,
        reason,
        availableAfter,
        heldAfter,
        createdAt);
  }
}
