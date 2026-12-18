package tech.eyadsharkawy.ledgerlock.fees;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import tech.eyadsharkawy.ledgerlock.audit.AuditService;
import tech.eyadsharkawy.ledgerlock.fees.FeeConfigDtos.FeeConfigView;
import tech.eyadsharkawy.ledgerlock.fees.FeeConfigDtos.PromotionView;
import tech.eyadsharkawy.ledgerlock.fees.FeeConfigDtos.UpdateFeeConfigRequest;
import tech.eyadsharkawy.ledgerlock.fees.FeeConfigDtos.UpsertPromotionRequest;

class RuntimeFeeConfigServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-18T12:00:00Z");
  private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  @Test
  void updatesFeeRulesAtRuntimeAndRecalculatesImmediatelyWithAuditLog() {
    FeeRuleRepository feeRuleRepository = mock(FeeRuleRepository.class);
    PromotionRepository promotionRepository = mock(PromotionRepository.class);
    AuditService auditService = mock(AuditService.class);

    java.util.concurrent.atomic.AtomicReference<FeeRuleEntity> storedRule =
        new java.util.concurrent.atomic.AtomicReference<>();
    when(feeRuleRepository.findById(FeeRuleEntity.SINGLETON_ID))
        .thenAnswer(invocation -> Optional.ofNullable(storedRule.get()));
    when(feeRuleRepository.save(any(FeeRuleEntity.class)))
        .thenAnswer(
            invocation -> {
              FeeRuleEntity entity = invocation.getArgument(0);
              storedRule.set(entity);
              return entity;
            });
    when(promotionRepository.findAllByOrderByStartsAtAsc()).thenReturn(List.of());

    RuntimeFeeConfigService service =
        new RuntimeFeeConfigService(
            defaultFeeProperties(),
            feeRuleRepository,
            promotionRepository,
            auditService,
            FIXED_CLOCK);

    FeeCalculator calculator = new FeeCalculator(service, service, FIXED_CLOCK);

    // Before update: default fixed fee 2.50 EGP
    FeeBreakdown initial =
        calculator.calculate("ELECTROCO", ServiceCategory.ELECTRICITY, new BigDecimal("100.00"));
    assertEquals(new BigDecimal("2.50"), initial.serviceFee());

    // Update fixed fee to 5.00 EGP at runtime
    FeeConfigView updated =
        service.updateFeeConfig(
            new UpdateFeeConfigRequest(
                new BigDecimal("5.00"),
                new BigDecimal("0.40"),
                new BigDecimal("0.015"),
                new BigDecimal("1.00"),
                new BigDecimal("100.00"),
                new BigDecimal("2.00"),
                new BigDecimal("4.00"),
                "Seasonal fee adjustment"));

    assertEquals(new BigDecimal("5.00"), updated.fixedFee());
    verify(auditService)
        .log(eq("FEE_CONFIG_UPDATED"), eq("FEE_CONFIG"), any(), eq("Seasonal fee adjustment"));

    // Next calculation immediately reflects 5.00 EGP
    FeeBreakdown afterUpdate =
        calculator.calculate("ELECTROCO", ServiceCategory.ELECTRICITY, new BigDecimal("100.00"));
    assertEquals(new BigDecimal("5.00"), afterUpdate.serviceFee());
  }

  @Test
  void managesPromotionsAtRuntimeWithAuditLog() {
    FeeRuleRepository feeRuleRepository = mock(FeeRuleRepository.class);
    PromotionRepository promotionRepository = mock(PromotionRepository.class);
    AuditService auditService = mock(AuditService.class);

    when(feeRuleRepository.findById(FeeRuleEntity.SINGLETON_ID)).thenReturn(Optional.empty());
    when(promotionRepository.findAllByOrderByStartsAtAsc()).thenReturn(List.of());
    when(promotionRepository.save(any(PromotionEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    RuntimeFeeConfigService service =
        new RuntimeFeeConfigService(
            defaultFeeProperties(),
            feeRuleRepository,
            promotionRepository,
            auditService,
            FIXED_CLOCK);

    assertFalse(service.hasActivePromotion("AQUACO", NOW));

    PromotionView created =
        service.createPromotion(
            new UpsertPromotionRequest(
                "AQUACO", NOW.minusSeconds(60), NOW.plusSeconds(3600), "Winter promo"));
    assertEquals("AQUACO", created.billerCode());
    verify(auditService)
        .log(
            eq("PROMOTION_CREATED"),
            eq("PROMOTION"),
            eq(created.id().toString()),
            eq("Winter promo"));

    PromotionEntity stored =
        PromotionEntity.create(
            created.id(), "AQUACO", NOW.minusSeconds(60), NOW.plusSeconds(3600), NOW);
    when(promotionRepository.findAllByOrderByStartsAtAsc()).thenReturn(List.of(stored));
    when(promotionRepository.findById(created.id())).thenReturn(Optional.of(stored));

    assertTrue(service.hasActivePromotion("AQUACO", NOW));

    service.deletePromotion(created.id(), "Promo ended early");
    verify(promotionRepository).delete(stored);
    verify(auditService)
        .log(
            eq("PROMOTION_DELETED"),
            eq("PROMOTION"),
            eq(created.id().toString()),
            eq("Promo ended early"));
  }

  private static FeeProperties defaultFeeProperties() {
    return new FeeProperties(
        new BigDecimal("2.50"),
        new BigDecimal("0.40"),
        new FeeProperties.Mobile(new BigDecimal("0.015"), new BigDecimal("1.00")),
        new FeeProperties.Internet(
            new BigDecimal("100.00"), new BigDecimal("2.00"), new BigDecimal("4.00")),
        List.of());
  }
}
