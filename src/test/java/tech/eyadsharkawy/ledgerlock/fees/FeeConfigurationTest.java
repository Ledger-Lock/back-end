package tech.eyadsharkawy.ledgerlock.fees;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.io.ClassPathResource;

class FeeConfigurationTest {

  private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

  private final ApplicationContextRunner contextRunner =
      new ApplicationContextRunner()
          .withUserConfiguration(FeeConfiguration.class)
          .withBean(Clock.class, () -> Clock.fixed(NOW, ZoneOffset.UTC))
          .withPropertyValues(
              "ledgerlock.fees.fixed-fee=2.50",
              "ledgerlock.fees.agent-commission-rate=0.40",
              "ledgerlock.fees.mobile.percentage-rate=0.015",
              "ledgerlock.fees.mobile.minimum-fee=1.00",
              "ledgerlock.fees.internet.tier-threshold=200.00",
              "ledgerlock.fees.internet.low-tier-fee=2.00",
              "ledgerlock.fees.internet.high-tier-fee=4.00",
              "ledgerlock.fees.promotions[0].biller-code=ELEC-01",
              "ledgerlock.fees.promotions[0].starts-at=2026-12-16T10:00:00Z",
              "ledgerlock.fees.promotions[0].ends-at=2026-12-17T10:00:00Z");

  @Test
  void bindsFeeRulesAndActivePromotionIntoFeeCalculator() {
    contextRunner.run(
        context -> {
          assertNull(context.getStartupFailure());
          FeeCalculator calculator = context.getBean(FeeCalculator.class);

          FeeBreakdown promoQuote =
              calculator.calculate(
                  "ELEC-01", ServiceCategory.ELECTRICITY, new BigDecimal("75.00"), true);

          assertEquals(new BigDecimal("0.00"), promoQuote.serviceFee());
          assertEquals(new BigDecimal("0.00"), promoQuote.agentCommission());
          assertEquals(new BigDecimal("75.00"), promoQuote.totalAmount());
          assertTrue(promoQuote.promotionApplied());

          FeeBreakdown agentQuote =
              calculator.calculate(
                  "ELECTROCO", ServiceCategory.ELECTRICITY, new BigDecimal("75.00"), true);

          assertEquals(new BigDecimal("2.50"), agentQuote.serviceFee());
          assertEquals(new BigDecimal("1.00"), agentQuote.agentCommission());
          assertEquals(new BigDecimal("77.50"), agentQuote.totalAmount());
          assertFalse(agentQuote.promotionApplied());
        });
  }

  @Test
  void applicationDefaultsInternetFeeThresholdToAssignmentValue() {
    YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
    yaml.setResources(new ClassPathResource("application.yaml"));
    Properties properties = yaml.getObject();

    assertEquals(
        0,
        new BigDecimal(properties.getProperty("ledgerlock.fees.internet.tier-threshold"))
            .compareTo(new BigDecimal("200.00")));
  }
}
