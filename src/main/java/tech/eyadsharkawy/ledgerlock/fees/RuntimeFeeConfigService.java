package tech.eyadsharkawy.ledgerlock.fees;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.eyadsharkawy.ledgerlock.audit.AuditService;
import tech.eyadsharkawy.ledgerlock.fees.FeeConfigDtos.FeeConfigView;
import tech.eyadsharkawy.ledgerlock.fees.FeeConfigDtos.FeePolicy;
import tech.eyadsharkawy.ledgerlock.fees.FeeConfigDtos.PromotionView;
import tech.eyadsharkawy.ledgerlock.fees.FeeConfigDtos.UpdateFeeConfigRequest;
import tech.eyadsharkawy.ledgerlock.fees.FeeConfigDtos.UpsertPromotionRequest;

@Service
class RuntimeFeeConfigService implements FeePolicyProvider, PromotionService {

  private static final String SOURCE_DATABASE = "DATABASE";
  private static final String ENTITY_PROMOTION = "PROMOTION";

  private final FeePolicy defaultPolicy;
  private final List<Promotion> configuredPromotions;
  private final FeeRuleRepository feeRuleRepository;
  private final PromotionRepository promotionRepository;
  private final AuditService auditService;
  private final Clock clock;

  RuntimeFeeConfigService(
      FeeProperties properties,
      FeeRuleRepository feeRuleRepository,
      PromotionRepository promotionRepository,
      AuditService auditService,
      Clock clock) {
    this.defaultPolicy = FeePolicy.fromProperties(properties);
    this.configuredPromotions =
        properties.promotions().stream()
            .map(FeeProperties.PromotionProperties::toPromotion)
            .toList();
    this.feeRuleRepository = feeRuleRepository;
    this.promotionRepository = promotionRepository;
    this.auditService = auditService;
    this.clock = clock;
  }

  @Override
  @Transactional(readOnly = true)
  public FeePolicy currentPolicy() {
    return feeRuleRepository
        .findById(FeeRuleEntity.SINGLETON_ID)
        .map(FeeRuleEntity::toPolicy)
        .orElse(defaultPolicy);
  }

  @Transactional(readOnly = true)
  FeeConfigView getFeeConfig() {
    return feeRuleRepository
        .findById(FeeRuleEntity.SINGLETON_ID)
        .map(entity -> FeeConfigView.from(entity.toPolicy(), entity.updatedAt()))
        .orElseGet(() -> FeeConfigView.from(defaultPolicy, null));
  }

  @Transactional
  FeeConfigView updateFeeConfig(UpdateFeeConfigRequest request) {
    FeePolicy policy = request.toPolicy();
    Instant now = Instant.now(clock);
    FeeRuleEntity existing = feeRuleRepository.findById(FeeRuleEntity.SINGLETON_ID).orElse(null);
    FeeRuleEntity saved =
        feeRuleRepository.save(FeeRuleEntity.createOrUpdate(existing, policy, now));
    auditService.log(
        "FEE_CONFIG_UPDATED",
        "FEE_CONFIG",
        String.valueOf(FeeRuleEntity.SINGLETON_ID),
        request.reason().trim());
    return FeeConfigView.from(saved.toPolicy(), saved.updatedAt());
  }

  @Override
  @Transactional(readOnly = true)
  public boolean hasActivePromotion(String billerCode, Instant instant) {
    if (configuredPromotions.stream().anyMatch(p -> p.appliesTo(billerCode, instant))) {
      return true;
    }
    return promotionRepository.findAllByOrderByStartsAtAsc().stream()
        .map(PromotionEntity::toPromotion)
        .anyMatch(p -> p.appliesTo(billerCode, instant));
  }

  @Transactional(readOnly = true)
  List<PromotionView> listPromotions() {
    List<PromotionView> result = new ArrayList<>();
    for (Promotion configured : configuredPromotions) {
      result.add(
          new PromotionView(
              null, configured.billerCode(), configured.startsAt(), configured.endsAt(), "CONFIG"));
    }
    for (PromotionEntity entity : promotionRepository.findAllByOrderByStartsAtAsc()) {
      result.add(
          new PromotionView(
              entity.id(),
              entity.billerCode(),
              entity.startsAt(),
              entity.endsAt(),
              SOURCE_DATABASE));
    }
    return List.copyOf(result);
  }

  @Transactional
  PromotionView createPromotion(UpsertPromotionRequest request) {
    Instant now = Instant.now(clock);
    UUID id = UUID.randomUUID();
    PromotionEntity entity =
        PromotionEntity.create(id, request.billerCode(), request.startsAt(), request.endsAt(), now);
    PromotionEntity saved = promotionRepository.save(entity);
    auditService.log(
        "PROMOTION_CREATED", ENTITY_PROMOTION, saved.id().toString(), request.reason().trim());
    return new PromotionView(
        saved.id(), saved.billerCode(), saved.startsAt(), saved.endsAt(), SOURCE_DATABASE);
  }

  @Transactional
  PromotionView updatePromotion(UUID promotionId, UpsertPromotionRequest request) {
    PromotionEntity entity =
        promotionRepository
            .findById(promotionId)
            .orElseThrow(() -> new FeePromotionNotFoundException(promotionId));
    entity.update(request.billerCode(), request.startsAt(), request.endsAt(), Instant.now(clock));
    PromotionEntity saved = promotionRepository.save(entity);
    auditService.log(
        "PROMOTION_UPDATED", ENTITY_PROMOTION, saved.id().toString(), request.reason().trim());
    return new PromotionView(
        saved.id(), saved.billerCode(), saved.startsAt(), saved.endsAt(), SOURCE_DATABASE);
  }

  @Transactional
  void deletePromotion(UUID promotionId, String reason) {
    if (reason == null || reason.isBlank()) {
      throw new IllegalArgumentException("reason must not be blank");
    }
    PromotionEntity entity =
        promotionRepository
            .findById(promotionId)
            .orElseThrow(() -> new FeePromotionNotFoundException(promotionId));
    promotionRepository.delete(entity);
    auditService.log("PROMOTION_DELETED", ENTITY_PROMOTION, promotionId.toString(), reason.trim());
  }
}
