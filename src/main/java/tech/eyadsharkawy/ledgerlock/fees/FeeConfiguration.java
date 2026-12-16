package tech.eyadsharkawy.ledgerlock.fees;

import java.time.Clock;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(FeeProperties.class)
class FeeConfiguration {

  @Bean
  PromotionService promotionService(FeeProperties properties) {
    List<Promotion> promotions =
        properties.promotions().stream()
            .map(FeeProperties.PromotionProperties::toPromotion)
            .toList();
    return new ConfiguredPromotionService(promotions);
  }

  @Bean
  FeeCalculator feeCalculator(
      FeeProperties properties, PromotionService promotionService, Clock clock) {
    FeeProperties.Mobile mobile = properties.mobile();
    FeeProperties.Internet internet = properties.internet();
    return new FeeCalculator(
        List.of(
            new FixedFeeStrategy(properties.fixedFee()),
            new PercentageWithMinimumFeeStrategy(mobile.percentageRate(), mobile.minimumFee()),
            new TieredInternetFeeStrategy(
                internet.tierThreshold(), internet.lowTierFee(), internet.highTierFee())),
        promotionService,
        properties.agentCommissionRate(),
        clock);
  }
}
