package tech.eyadsharkawy.ledgerlock.fraud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;
import tech.eyadsharkawy.ledgerlock.audit.AuditService;
import tech.eyadsharkawy.ledgerlock.fraud.FraudConfigDtos.FraudLimitsView;
import tech.eyadsharkawy.ledgerlock.fraud.FraudConfigDtos.UpdateFraudLimitsRequest;

class RuntimeFraudConfigServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-18T12:00:00Z");
  private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  @Test
  void updatesFraudLimitsAtRuntimeAndAppliesImmediatelyToRulesWithAuditLog() {
    FraudLimitRepository repository = mock(FraudLimitRepository.class);
    AuditService auditService = mock(AuditService.class);

    java.util.concurrent.atomic.AtomicReference<FraudLimitEntity> storedLimits =
        new java.util.concurrent.atomic.AtomicReference<>();
    when(repository.findById(FraudLimitEntity.SINGLETON_ID))
        .thenAnswer(invocation -> Optional.ofNullable(storedLimits.get()));
    when(repository.save(any(FraudLimitEntity.class)))
        .thenAnswer(
            invocation -> {
              FraudLimitEntity entity = invocation.getArgument(0);
              storedLimits.set(entity);
              return entity;
            });

    RuntimeFraudConfigService service =
        new RuntimeFraudConfigService(
            defaultFraudProperties(), repository, auditService, FIXED_CLOCK);

    DailyPaymentLimitRule dailyRule = new DailyPaymentLimitRule(service);
    PaymentRiskContext context =
        new PaymentRiskContext(
            UUID.randomUUID(),
            new BigDecimal("400.00"),
            new BigDecimal("4800.00"),
            0,
            VerificationLevel.BASIC,
            true,
            false,
            null,
            NOW,
            null);

    // Default BASIC daily limit is 5,000.00 -> 4,800 + 400 = 5,200 exceeds limit
    assertTrue(dailyRule.evaluate(context).isPresent());

    FraudLimitsView updated =
        service.updateFraudLimits(
            new UpdateFraudLimitsRequest(
                new BigDecimal("5.00"),
                new BigDecimal("10000.00"),
                new BigDecimal("6000.00"),
                new BigDecimal("30000.00"),
                5,
                60L,
                600L,
                "Temporary holiday limit increase"));

    assertEquals(new BigDecimal("6000.00"), updated.basicDailyLimit());
    verify(auditService)
        .log(
            eq("FRAUD_LIMITS_UPDATED"),
            eq("FRAUD_LIMITS"),
            any(),
            eq("Temporary holiday limit increase"));

    // Next evaluation immediately uses 6,000.00
    assertTrue(dailyRule.evaluate(context).isEmpty());
  }

  private static FraudProperties defaultFraudProperties() {
    return new FraudProperties(
        new BigDecimal("5.00"),
        new BigDecimal("10000.00"),
        new BigDecimal("5000.00"),
        new BigDecimal("30000.00"),
        5,
        Duration.ofSeconds(60),
        Duration.ofMinutes(10),
        ZoneId.of("Africa/Cairo"));
  }
}
