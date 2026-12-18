package tech.eyadsharkawy.ledgerlock.fees;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Entity
@Table(name = "promotions")
class PromotionEntity {

  @Id private UUID id;

  @Column(name = "biller_code", nullable = false, length = 64)
  private String billerCode;

  @Column(name = "starts_at", nullable = false)
  private Instant startsAt;

  @Column(name = "ends_at", nullable = false)
  private Instant endsAt;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected PromotionEntity() {}

  static PromotionEntity create(
      UUID id, String billerCode, Instant startsAt, Instant endsAt, Instant now) {
    final Instant truncatedNow = now.truncatedTo(ChronoUnit.MICROS);
    PromotionEntity entity = new PromotionEntity();
    entity.id = id;
    entity.billerCode = Promotion.validateAndNormalizeBillerCode(billerCode, startsAt, endsAt);
    entity.startsAt = startsAt.truncatedTo(ChronoUnit.MICROS);
    entity.endsAt = endsAt.truncatedTo(ChronoUnit.MICROS);
    entity.createdAt = truncatedNow;
    entity.updatedAt = truncatedNow;
    return entity;
  }

  void update(String billerCode, Instant startsAt, Instant endsAt, Instant now) {
    this.billerCode = Promotion.validateAndNormalizeBillerCode(billerCode, startsAt, endsAt);
    this.startsAt = startsAt.truncatedTo(ChronoUnit.MICROS);
    this.endsAt = endsAt.truncatedTo(ChronoUnit.MICROS);
    this.updatedAt = now.truncatedTo(ChronoUnit.MICROS);
  }

  UUID id() {
    return id;
  }

  String billerCode() {
    return billerCode;
  }

  Instant startsAt() {
    return startsAt;
  }

  Instant endsAt() {
    return endsAt;
  }

  Promotion toPromotion() {
    return new Promotion(billerCode, startsAt, endsAt);
  }
}
