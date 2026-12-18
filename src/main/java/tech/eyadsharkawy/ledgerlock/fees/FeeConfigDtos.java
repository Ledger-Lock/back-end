package tech.eyadsharkawy.ledgerlock.fees;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Request and response DTOs for runtime fee and promotion configuration. */
public final class FeeConfigDtos {

  private FeeConfigDtos() {}

  /** Validated fee policy values used by {@link FeeCalculator}. */
  public record FeePolicy(
      BigDecimal fixedFee,
      BigDecimal agentCommissionRate,
      BigDecimal mobilePercentageRate,
      BigDecimal mobileMinimumFee,
      BigDecimal internetTierThreshold,
      BigDecimal internetLowTierFee,
      BigDecimal internetHighTierFee) {

    /** Validates and normalizes all fee policy values. */
    public FeePolicy {
      fixedFee = normalizeMoney(fixedFee, "fixedFee");
      agentCommissionRate = validateRate(agentCommissionRate, "agentCommissionRate");
      mobilePercentageRate = validateRate(mobilePercentageRate, "mobilePercentageRate");
      mobileMinimumFee = normalizeMoney(mobileMinimumFee, "mobileMinimumFee");
      internetTierThreshold = normalizeMoney(internetTierThreshold, "internetTierThreshold");
      internetLowTierFee = normalizeMoney(internetLowTierFee, "internetLowTierFee");
      internetHighTierFee = normalizeMoney(internetHighTierFee, "internetHighTierFee");
      if (internetHighTierFee.compareTo(internetLowTierFee) < 0) {
        throw new IllegalArgumentException(
            "internetHighTierFee must not be less than internetLowTierFee");
      }
    }

    static FeePolicy fromProperties(FeeProperties properties) {
      return new FeePolicy(
          properties.fixedFee(),
          properties.agentCommissionRate(),
          properties.mobile().percentageRate(),
          properties.mobile().minimumFee(),
          properties.internet().tierThreshold(),
          properties.internet().lowTierFee(),
          properties.internet().highTierFee());
    }

    private static BigDecimal normalizeMoney(BigDecimal value, String name) {
      Objects.requireNonNull(value, name + " must not be null");
      BigDecimal scaled = value.setScale(2, RoundingMode.HALF_UP);
      if (scaled.compareTo(BigDecimal.ZERO) <= 0) {
        throw new IllegalArgumentException(name + " must be positive");
      }
      return scaled;
    }

    private static BigDecimal validateRate(BigDecimal value, String name) {
      if (value == null
          || value.compareTo(BigDecimal.ZERO) <= 0
          || value.compareTo(BigDecimal.ONE) > 0) {
        throw new IllegalArgumentException(name + " must be greater than 0 and at most 1");
      }
      return value;
    }
  }

  /** Request payload to update runtime fee rules. */
  public record UpdateFeeConfigRequest(
      @NotNull @DecimalMin("0.01") BigDecimal fixedFee,
      @NotNull @DecimalMin("0.0001") @DecimalMax("1.0") BigDecimal agentCommissionRate,
      @NotNull @DecimalMin("0.0001") @DecimalMax("1.0") BigDecimal mobilePercentageRate,
      @NotNull @DecimalMin("0.01") BigDecimal mobileMinimumFee,
      @NotNull @DecimalMin("0.01") BigDecimal internetTierThreshold,
      @NotNull @DecimalMin("0.01") BigDecimal internetLowTierFee,
      @NotNull @DecimalMin("0.01") BigDecimal internetHighTierFee,
      @NotBlank @Size(max = 500) String reason) {

    FeePolicy toPolicy() {
      return new FeePolicy(
          fixedFee,
          agentCommissionRate,
          mobilePercentageRate,
          mobileMinimumFee,
          internetTierThreshold,
          internetLowTierFee,
          internetHighTierFee);
    }
  }

  /** Current active fee configuration view. */
  public record FeeConfigView(
      BigDecimal fixedFee,
      BigDecimal agentCommissionRate,
      BigDecimal mobilePercentageRate,
      BigDecimal mobileMinimumFee,
      BigDecimal internetTierThreshold,
      BigDecimal internetLowTierFee,
      BigDecimal internetHighTierFee,
      Instant updatedAt) {

    static FeeConfigView from(FeePolicy policy, Instant updatedAt) {
      return new FeeConfigView(
          policy.fixedFee(),
          policy.agentCommissionRate(),
          policy.mobilePercentageRate(),
          policy.mobileMinimumFee(),
          policy.internetTierThreshold(),
          policy.internetLowTierFee(),
          policy.internetHighTierFee(),
          updatedAt);
    }
  }

  /** Request payload to create or update a promotion window. */
  public record UpsertPromotionRequest(
      @NotBlank @Size(max = 64) String billerCode,
      @NotNull Instant startsAt,
      @NotNull Instant endsAt,
      @NotBlank @Size(max = 500) String reason) {}

  /** Promotion window view returned by the admin configuration API. */
  public record PromotionView(
      UUID id, String billerCode, Instant startsAt, Instant endsAt, String source) {}
}
