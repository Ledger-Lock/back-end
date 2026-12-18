package tech.eyadsharkawy.ledgerlock.integration.topupnet;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Entity
@Table(name = "biller_callbacks")
class BillerCallbackEntity {

  @Id private UUID id;

  @Column(name = "biller_code", nullable = false, length = 30)
  private String billerCode;

  @Column(nullable = false, length = 100)
  private String reference;

  @Column(nullable = false, length = 20)
  private String status;

  @Column(length = 4000)
  private String payload;

  @Column(name = "dedupe_key", unique = true, length = 150)
  private String dedupeKey;

  @Column(name = "is_duplicate", nullable = false)
  private boolean duplicate;

  @Column(name = "received_at", nullable = false, updatable = false)
  private Instant receivedAt;

  protected BillerCallbackEntity() {}

  BillerCallbackEntity(
      String billerCode,
      String reference,
      String status,
      String payload,
      String dedupeKey,
      boolean duplicate,
      Clock clock) {
    this.id = UUID.randomUUID();
    this.billerCode = billerCode;
    this.reference = reference;
    this.status = status;
    this.payload = payload;
    this.dedupeKey = dedupeKey;
    this.duplicate = duplicate;
    this.receivedAt = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
  }

  String reference() {
    return reference;
  }

  String status() {
    return status;
  }

  String payload() {
    return payload;
  }

  boolean duplicate() {
    return duplicate;
  }
}
