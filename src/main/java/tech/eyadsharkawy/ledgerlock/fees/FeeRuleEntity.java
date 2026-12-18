package tech.eyadsharkawy.ledgerlock.fees;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Entity
@Table(name = "fee_rules")
class FeeRuleEntity {

  static final int SINGLETON_ID = 1;

  @Id private Integer id;

  @Column(name = "fixed_fee", nullable = false, precision = 19, scale = 2)
  private BigDecimal fixedFee;

  @Column(name = "agent_commission_rate", nullable = false, precision = 7, scale = 4)
  private BigDecimal agentCommissionRate;

  @Column(name = "mobile_percentage_rate", nullable = false, precision = 7, scale = 4)
  private BigDecimal mobilePercentageRate;

  @Column(name = "mobile_minimum_fee", nullable = false, precision = 19, scale = 2)
  private BigDecimal mobileMinimumFee;

  @Column(name = "internet_tier_threshold", nullable = false, precision = 19, scale = 2)
  private BigDecimal internetTierThreshold;

  @Column(name = "internet_low_tier_fee", nullable = false, precision = 19, scale = 2)
  private BigDecimal internetLowTierFee;

  @Column(name = "internet_high_tier_fee", nullable = false, precision = 19, scale = 2)
  private BigDecimal internetHighTierFee;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected FeeRuleEntity() {}

  static FeeRuleEntity createOrUpdate(
      FeeRuleEntity existing, FeeConfigDtos.FeePolicy policy, Instant now) {
    FeeRuleEntity entity = existing == null ? new FeeRuleEntity() : existing;
    entity.id = SINGLETON_ID;
    entity.fixedFee = policy.fixedFee();
    entity.agentCommissionRate = policy.agentCommissionRate();
    entity.mobilePercentageRate = policy.mobilePercentageRate();
    entity.mobileMinimumFee = policy.mobileMinimumFee();
    entity.internetTierThreshold = policy.internetTierThreshold();
    entity.internetLowTierFee = policy.internetLowTierFee();
    entity.internetHighTierFee = policy.internetHighTierFee();
    entity.updatedAt = now.truncatedTo(ChronoUnit.MICROS);
    return entity;
  }

  FeeConfigDtos.FeePolicy toPolicy() {
    return new FeeConfigDtos.FeePolicy(
        fixedFee,
        agentCommissionRate,
        mobilePercentageRate,
        mobileMinimumFee,
        internetTierThreshold,
        internetLowTierFee,
        internetHighTierFee);
  }

  Instant updatedAt() {
    return updatedAt;
  }
}
