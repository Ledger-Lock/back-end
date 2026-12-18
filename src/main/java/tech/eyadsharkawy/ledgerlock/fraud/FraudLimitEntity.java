package tech.eyadsharkawy.ledgerlock.fraud;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

@Entity
@Table(name = "fraud_limits")
class FraudLimitEntity {

  static final int SINGLETON_ID = 1;

  @Id private Integer id;

  @Column(name = "single_payment_minimum", nullable = false, precision = 19, scale = 2)
  private BigDecimal singlePaymentMinimum;

  @Column(name = "single_payment_maximum", nullable = false, precision = 19, scale = 2)
  private BigDecimal singlePaymentMaximum;

  @Column(name = "basic_daily_limit", nullable = false, precision = 19, scale = 2)
  private BigDecimal basicDailyLimit;

  @Column(name = "verified_daily_limit", nullable = false, precision = 19, scale = 2)
  private BigDecimal verifiedDailyLimit;

  @Column(name = "max_attempts", nullable = false)
  private int maxAttempts;

  @Column(name = "velocity_window_seconds", nullable = false)
  private long velocityWindowSeconds;

  @Column(name = "velocity_block_seconds", nullable = false)
  private long velocityBlockSeconds;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected FraudLimitEntity() {}

  static FraudLimitEntity createOrUpdate(
      FraudLimitEntity existing, FraudProperties policy, Instant now) {
    FraudLimitEntity entity = existing == null ? new FraudLimitEntity() : existing;
    entity.id = SINGLETON_ID;
    entity.singlePaymentMinimum = policy.singlePaymentMinimum();
    entity.singlePaymentMaximum = policy.singlePaymentMaximum();
    entity.basicDailyLimit = policy.basicDailyLimit();
    entity.verifiedDailyLimit = policy.verifiedDailyLimit();
    entity.maxAttempts = policy.maxAttempts();
    entity.velocityWindowSeconds = policy.velocityWindow().toSeconds();
    entity.velocityBlockSeconds = policy.velocityBlockDuration().toSeconds();
    entity.updatedAt = now.truncatedTo(ChronoUnit.MICROS);
    return entity;
  }

  FraudProperties toProperties(ZoneId accountingZone) {
    return new FraudProperties(
        singlePaymentMinimum,
        singlePaymentMaximum,
        basicDailyLimit,
        verifiedDailyLimit,
        maxAttempts,
        Duration.ofSeconds(velocityWindowSeconds),
        Duration.ofSeconds(velocityBlockSeconds),
        accountingZone);
  }

  Instant updatedAt() {
    return updatedAt;
  }
}
