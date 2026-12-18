package tech.eyadsharkawy.ledgerlock.fraud;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

/** Request and response DTOs for runtime fraud limit configuration. */
public final class FraudConfigDtos {

  private FraudConfigDtos() {}

  /** Request payload to update runtime fraud limits and velocity settings. */
  public record UpdateFraudLimitsRequest(
      @NotNull @DecimalMin("0.01") BigDecimal singlePaymentMinimum,
      @NotNull @DecimalMin("0.01") BigDecimal singlePaymentMaximum,
      @NotNull @DecimalMin("0.01") BigDecimal basicDailyLimit,
      @NotNull @DecimalMin("0.01") BigDecimal verifiedDailyLimit,
      @Min(1) int maxAttempts,
      @Min(1) long velocityWindowSeconds,
      @Min(1) long velocityBlockDurationSeconds,
      @NotBlank @Size(max = 500) String reason) {

    FraudProperties toProperties(ZoneId accountingZone) {
      return new FraudProperties(
          singlePaymentMinimum.setScale(2, RoundingMode.HALF_UP),
          singlePaymentMaximum.setScale(2, RoundingMode.HALF_UP),
          basicDailyLimit.setScale(2, RoundingMode.HALF_UP),
          verifiedDailyLimit.setScale(2, RoundingMode.HALF_UP),
          maxAttempts,
          Duration.ofSeconds(velocityWindowSeconds),
          Duration.ofSeconds(velocityBlockDurationSeconds),
          accountingZone);
    }
  }

  /** Active fraud limits and velocity policy view. */
  public record FraudLimitsView(
      BigDecimal singlePaymentMinimum,
      BigDecimal singlePaymentMaximum,
      BigDecimal basicDailyLimit,
      BigDecimal verifiedDailyLimit,
      int maxAttempts,
      long velocityWindowSeconds,
      long velocityBlockDurationSeconds,
      String accountingZone,
      Instant updatedAt) {

    static FraudLimitsView from(FraudProperties policy, Instant updatedAt) {
      return new FraudLimitsView(
          policy.singlePaymentMinimum(),
          policy.singlePaymentMaximum(),
          policy.basicDailyLimit(),
          policy.verifiedDailyLimit(),
          policy.maxAttempts(),
          policy.velocityWindow().toSeconds(),
          policy.velocityBlockDuration().toSeconds(),
          policy.accountingZone().getId(),
          updatedAt);
    }
  }
}
