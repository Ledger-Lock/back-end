package tech.eyadsharkawy.ledgerlock.fraud;

import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.eyadsharkawy.ledgerlock.audit.AuditService;
import tech.eyadsharkawy.ledgerlock.fraud.FraudConfigDtos.FraudLimitsView;
import tech.eyadsharkawy.ledgerlock.fraud.FraudConfigDtos.UpdateFraudLimitsRequest;

@Service
class RuntimeFraudConfigService implements FraudPolicyProvider {

  private final FraudProperties defaultProperties;
  private final FraudLimitRepository repository;
  private final AuditService auditService;
  private final Clock clock;

  RuntimeFraudConfigService(
      FraudProperties defaultProperties,
      FraudLimitRepository repository,
      AuditService auditService,
      Clock clock) {
    this.defaultProperties = defaultProperties;
    this.repository = repository;
    this.auditService = auditService;
    this.clock = clock;
  }

  @Override
  @Transactional(readOnly = true)
  public FraudProperties currentPolicy() {
    return repository
        .findById(FraudLimitEntity.SINGLETON_ID)
        .map(entity -> entity.toProperties(defaultProperties.accountingZone()))
        .orElse(defaultProperties);
  }

  @Transactional(readOnly = true)
  FraudLimitsView getFraudLimits() {
    return repository
        .findById(FraudLimitEntity.SINGLETON_ID)
        .map(
            entity ->
                FraudLimitsView.from(
                    entity.toProperties(defaultProperties.accountingZone()), entity.updatedAt()))
        .orElseGet(() -> FraudLimitsView.from(defaultProperties, null));
  }

  @Transactional
  FraudLimitsView updateFraudLimits(UpdateFraudLimitsRequest request) {
    FraudProperties policy = request.toProperties(defaultProperties.accountingZone());
    Instant now = Instant.now(clock);
    FraudLimitEntity existing = repository.findById(FraudLimitEntity.SINGLETON_ID).orElse(null);
    FraudLimitEntity saved =
        repository.save(FraudLimitEntity.createOrUpdate(existing, policy, now));
    auditService.log(
        "FRAUD_LIMITS_UPDATED",
        "FRAUD_LIMITS",
        String.valueOf(FraudLimitEntity.SINGLETON_ID),
        request.reason().trim());
    return FraudLimitsView.from(
        saved.toProperties(defaultProperties.accountingZone()), saved.updatedAt());
  }
}
