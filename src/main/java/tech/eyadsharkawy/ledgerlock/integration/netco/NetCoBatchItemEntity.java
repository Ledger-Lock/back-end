package tech.eyadsharkawy.ledgerlock.integration.netco;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Entity
@Table(name = "netco_batch_items")
class NetCoBatchItemEntity {

  @Id private UUID id;

  @Column(nullable = false, unique = true, length = 100)
  private String reference;

  @Column(name = "account_number", nullable = false, length = 50)
  private String accountNumber;

  @Column(nullable = false, precision = 19, scale = 2)
  private BigDecimal amount;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private NetCoItemStatus status = NetCoItemStatus.QUEUED;

  @Column(name = "batch_file", length = 200)
  private String batchFile;

  @Column(name = "error_code", length = 50)
  private String errorCode;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected NetCoBatchItemEntity() {}

  NetCoBatchItemEntity(String reference, String accountNumber, BigDecimal amount, Clock clock) {
    this.id = UUID.randomUUID();
    this.reference = reference;
    this.accountNumber = accountNumber;
    this.amount = amount;
    Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
    this.createdAt = now;
    this.updatedAt = now;
  }

  void markSent(String file, Clock clock) {
    this.status = NetCoItemStatus.SENT;
    this.batchFile = file;
    touch(clock);
  }

  void markPaid(Clock clock) {
    this.status = NetCoItemStatus.PAID;
    touch(clock);
  }

  void markFailed(String errorCode, Clock clock) {
    this.status = NetCoItemStatus.FAILED;
    this.errorCode = errorCode;
    touch(clock);
  }

  private void touch(Clock clock) {
    this.updatedAt = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
  }

  UUID id() {
    return id;
  }

  String reference() {
    return reference;
  }

  String accountNumber() {
    return accountNumber;
  }

  BigDecimal amount() {
    return amount;
  }

  NetCoItemStatus status() {
    return status;
  }

  String batchFile() {
    return batchFile;
  }

  String errorCode() {
    return errorCode;
  }
}
