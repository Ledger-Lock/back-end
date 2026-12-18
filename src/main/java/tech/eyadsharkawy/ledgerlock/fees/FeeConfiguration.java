package tech.eyadsharkawy.ledgerlock.fees;

import java.time.Clock;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(FeeProperties.class)
class FeeConfiguration {

  @Bean
  @ConditionalOnMissingBean(PromotionService.class)
  PromotionService promotionService(FeeProperties properties) {
    List<Promotion> promotions =
        properties.promotions().stream()
            .map(FeeProperties.PromotionProperties::toPromotion)
            .toList();
    return new ConfiguredPromotionService(promotions);
  }

  @Bean
  @ConditionalOnMissingBean(FeePolicyProvider.class)
  FeePolicyProvider feePolicyProvider(FeeProperties properties) {
    FeeConfigDtos.FeePolicy policy = FeeConfigDtos.FeePolicy.fromProperties(properties);
    return () -> policy;
  }

  @Bean
  FeeCalculator feeCalculator(
      FeePolicyProvider policyProvider, PromotionService promotionService, Clock clock) {
    return new FeeCalculator(policyProvider, promotionService, clock);
  }
}
