package tech.eyadsharkawy.ledgerlock.fees;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class FeeCalculatorTest {

  private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final BigDecimal AGENT_COMMISSION_RATE = new BigDecimal("0.40");
  private static final FeeCalculator CALCULATOR =
      new FeeCalculator(
          List.of(
              new FixedFeeStrategy(new BigDecimal("2.50")),
              new PercentageWithMinimumFeeStrategy(new BigDecimal("0.015"), new BigDecimal("1.00")),
              new TieredInternetFeeStrategy(
                  new BigDecimal("200.00"), new BigDecimal("2.00"), new BigDecimal("4.00"))),
          new ConfiguredPromotionService(List.of()),
          AGENT_COMMISSION_RATE,
          CLOCK);

  @Test
  void calculatesFixedFeeForElectricityAndWater() {
    assertBreakdown("ELECTROCO", ServiceCategory.ELECTRICITY, "75", "2.50", "77.50");
    assertBreakdown("AQUACO", ServiceCategory.WATER, "75", "2.50", "77.50");
  }

  @Test
  void calculatesMobilePercentageAndMinimumWithHalfUpRounding() {
    assertBreakdown("TOPUPNET", ServiceCategory.MOBILE_TOPUP, "20", "1.00", "21.00");
    assertBreakdown("TOPUPNET", ServiceCategory.MOBILE_TOPUP, "101", "1.52", "102.52");
  }

  @Test
  void appliesInternetTierBelowAtAndAboveConfiguredThreshold() {
    assertBreakdown("NETCO", ServiceCategory.INTERNET, "50.00", "2.00", "52.00");
    assertBreakdown("NETCO", ServiceCategory.INTERNET, "100.00", "2.00", "102.00");
    assertBreakdown("NETCO", ServiceCategory.INTERNET, "200.00", "2.00", "202.00");
    assertBreakdown("NETCO", ServiceCategory.INTERNET, "200.01", "4.00", "204.01");
  }

  @Test
  void calculatesAgentCommissionWithHalfUpRoundingAndZeroWhenWaived() {
    FeeBreakdown fixedAgent =
        CALCULATOR.calculate(
            "ELECTROCO", ServiceCategory.ELECTRICITY, new BigDecimal("75.00"), true);
    assertEquals(new BigDecimal("2.50"), fixedAgent.serviceFee());
    assertEquals(new BigDecimal("1.00"), fixedAgent.agentCommission());
    assertEquals(new BigDecimal("77.50"), fixedAgent.totalAmount());

    FeeBreakdown mobileAgent =
        CALCULATOR.calculate(
            "TOPUPNET", ServiceCategory.MOBILE_TOPUP, new BigDecimal("101.00"), true);
    assertEquals(new BigDecimal("1.52"), mobileAgent.serviceFee());
    assertEquals(new BigDecimal("0.61"), mobileAgent.agentCommission());
    assertEquals(new BigDecimal("102.52"), mobileAgent.totalAmount());

    PromotionService promotions =
        new ConfiguredPromotionService(
            List.of(new Promotion("ELECTROCO", NOW.minusSeconds(60), NOW.plusSeconds(60))));
    FeeCalculator promoCalculator =
        new FeeCalculator(
            List.of(new FixedFeeStrategy(new BigDecimal("2.50"))),
            promotions,
            AGENT_COMMISSION_RATE,
            CLOCK);
    FeeBreakdown promoAgent =
        promoCalculator.calculate(
            "ELECTROCO", ServiceCategory.ELECTRICITY, new BigDecimal("75.00"), true);
    assertEquals(new BigDecimal("0.00"), promoAgent.serviceFee());
    assertEquals(new BigDecimal("0.00"), promoAgent.agentCommission());
    assertEquals(new BigDecimal("75.00"), promoAgent.totalAmount());
    assertTrue(promoAgent.promotionApplied());
  }

  @Test
  void activePromotionWaivesFeeAtStartAndInsideWindowOnlyForMatchingBiller() {
    PromotionService startPromotions =
        new ConfiguredPromotionService(List.of(new Promotion("ELEC-01", NOW, NOW.plusSeconds(60))));
    FeeCalculator atStart =
        new FeeCalculator(
            List.of(new FixedFeeStrategy(new BigDecimal("2.50"))),
            startPromotions,
            AGENT_COMMISSION_RATE,
            CLOCK);

    FeeBreakdown resultAtStart =
        atStart.calculate("elec-01", ServiceCategory.ELECTRICITY, new BigDecimal("50.00"));
    assertEquals(new BigDecimal("0.00"), resultAtStart.serviceFee());
    assertEquals(new BigDecimal("0.00"), resultAtStart.agentCommission());
    assertEquals(new BigDecimal("50.00"), resultAtStart.totalAmount());
    assertTrue(resultAtStart.promotionApplied());

    PromotionService futurePromotions =
        new ConfiguredPromotionService(
            List.of(new Promotion("ELEC-01", NOW.plusSeconds(1), NOW.plusSeconds(60))));
    FeeCalculator beforeStart =
        new FeeCalculator(
            List.of(new FixedFeeStrategy(new BigDecimal("2.50"))),
            futurePromotions,
            AGENT_COMMISSION_RATE,
            CLOCK);
    FeeBreakdown resultBeforeStart =
        beforeStart.calculate("ELEC-01", ServiceCategory.ELECTRICITY, new BigDecimal("50.00"));
    assertEquals(new BigDecimal("2.50"), resultBeforeStart.serviceFee());
    assertFalse(resultBeforeStart.promotionApplied());
  }

  @Test
  void promotionEndIsExclusiveAndDoesNotAffectAnotherBiller() {
    PromotionService endPromotions =
        new ConfiguredPromotionService(
            List.of(new Promotion("ELEC-01", NOW.minusSeconds(60), NOW)));
    FeeCalculator atEnd =
        new FeeCalculator(
            List.of(new FixedFeeStrategy(new BigDecimal("2.50"))),
            endPromotions,
            AGENT_COMMISSION_RATE,
            CLOCK);

    FeeBreakdown resultAtEnd =
        atEnd.calculate("ELEC-01", ServiceCategory.ELECTRICITY, new BigDecimal("50.00"));
    assertEquals(new BigDecimal("2.50"), resultAtEnd.serviceFee());
    assertFalse(resultAtEnd.promotionApplied());

    PromotionService activePromotions =
        new ConfiguredPromotionService(
            List.of(new Promotion("ELEC-01", NOW.minusSeconds(60), NOW.plusSeconds(60))));
    FeeCalculator otherBiller =
        new FeeCalculator(
            List.of(new FixedFeeStrategy(new BigDecimal("2.50"))),
            activePromotions,
            AGENT_COMMISSION_RATE,
            CLOCK);

    FeeBreakdown otherResult =
        otherBiller.calculate("ELEC-02", ServiceCategory.ELECTRICITY, new BigDecimal("50.00"));
    assertEquals(new BigDecimal("2.50"), otherResult.serviceFee());
    assertFalse(otherResult.promotionApplied());
  }

  @Test
  void rejectsInvalidCalculatorConfigurationAndArguments() {
    BigDecimal negativeAmount = new BigDecimal("-1");
    assertThrows(
        IllegalArgumentException.class,
        () -> CALCULATOR.calculate("TOPUPNET", ServiceCategory.MOBILE_TOPUP, negativeAmount));
    assertThrows(
        IllegalArgumentException.class,
        () -> CALCULATOR.calculate("TOPUPNET", ServiceCategory.MOBILE_TOPUP, BigDecimal.ZERO));
    assertThrows(
        IllegalArgumentException.class,
        () -> CALCULATOR.calculate(" ", ServiceCategory.INTERNET, BigDecimal.ONE));
    PromotionService emptyPromotions = new ConfiguredPromotionService(List.of());
    List<FeeStrategy> duplicateStrategies =
        List.of(
            new FixedFeeStrategy(new BigDecimal("2.50")),
            new FixedFeeStrategy(new BigDecimal("3.00")));
    assertThrows(
        IllegalArgumentException.class,
        () ->
            new FeeCalculator(duplicateStrategies, emptyPromotions, AGENT_COMMISSION_RATE, CLOCK));

    FeeCalculator fixedOnly =
        new FeeCalculator(
            List.of(new FixedFeeStrategy(new BigDecimal("2.50"))),
            emptyPromotions,
            AGENT_COMMISSION_RATE,
            CLOCK);
    BigDecimal ten = BigDecimal.TEN;
    assertThrows(
        IllegalArgumentException.class,
        () -> fixedOnly.calculate("NETCO", ServiceCategory.INTERNET, ten));

    List<FeeStrategy> singleStrategy = List.of(new FixedFeeStrategy(new BigDecimal("2.50")));
    BigDecimal overOne = new BigDecimal("1.01");
    assertThrows(
        IllegalArgumentException.class,
        () -> new FeeCalculator(singleStrategy, emptyPromotions, BigDecimal.ZERO, CLOCK));
    assertThrows(
        IllegalArgumentException.class,
        () -> new FeeCalculator(singleStrategy, emptyPromotions, overOne, CLOCK));
  }

  @Test
  void rejectsInvalidBreakdownPromotionStrategiesAndProperties() {
    BigDecimal negative = new BigDecimal("-0.01");
    assertThrows(
        IllegalArgumentException.class,
        () -> new FeeBreakdown(negative, BigDecimal.ZERO, BigDecimal.ZERO, false));
    assertThrows(
        IllegalArgumentException.class,
        () -> new FeeBreakdown(BigDecimal.TEN, negative, BigDecimal.ZERO, false));
    assertThrows(
        IllegalArgumentException.class,
        () -> new FeeBreakdown(BigDecimal.TEN, BigDecimal.ONE, negative, false));
    assertThrows(
        NullPointerException.class,
        () -> new FeeBreakdown(null, BigDecimal.ONE, BigDecimal.ZERO, false));

    BigDecimal maximumAmount = new BigDecimal("99999999999999999.99");
    BigDecimal oneCent = new BigDecimal("0.01");
    FeeBreakdown maximumBreakdown =
        new FeeBreakdown(maximumAmount, BigDecimal.ZERO, BigDecimal.ZERO, false);
    assertEquals(maximumAmount, maximumBreakdown.totalAmount());
    assertThrows(
        IllegalArgumentException.class,
        () -> new FeeBreakdown(maximumAmount, oneCent, BigDecimal.ZERO, false));

    Instant endAfterStart = NOW.plusSeconds(60);
    Instant endBeforeStart = NOW.minusSeconds(1);
    assertThrows(IllegalArgumentException.class, () -> new Promotion(" ", NOW, endAfterStart));
    assertThrows(IllegalArgumentException.class, () -> new Promotion("ELEC-01", NOW, NOW));
    assertThrows(
        IllegalArgumentException.class, () -> new Promotion("ELEC-01", NOW, endBeforeStart));

    BigDecimal two = new BigDecimal("2.00");
    BigDecimal one = new BigDecimal("1.00");
    BigDecimal overOne = new BigDecimal("1.50");
    BigDecimal mobileRate = new BigDecimal("0.015");
    assertThrows(IllegalArgumentException.class, () -> new FixedFeeStrategy(BigDecimal.ZERO));
    assertThrows(
        IllegalArgumentException.class,
        () -> new PercentageWithMinimumFeeStrategy(BigDecimal.ZERO, one));
    assertThrows(
        IllegalArgumentException.class, () -> new PercentageWithMinimumFeeStrategy(overOne, one));
    assertThrows(
        IllegalArgumentException.class,
        () -> new PercentageWithMinimumFeeStrategy(mobileRate, BigDecimal.ZERO));
    assertThrows(
        IllegalArgumentException.class,
        () -> new TieredInternetFeeStrategy(BigDecimal.ZERO, one, two));
    assertThrows(
        IllegalArgumentException.class, () -> new TieredInternetFeeStrategy(two, two, one));

    FeeProperties.Mobile validMobile = new FeeProperties.Mobile(mobileRate, new BigDecimal("1.00"));
    FeeProperties.Internet validInternet =
        new FeeProperties.Internet(new BigDecimal("200.00"), two, new BigDecimal("4.00"));
    FeeProperties propsWithNullPromotions =
        new FeeProperties(two, AGENT_COMMISSION_RATE, validMobile, validInternet, null);
    assertTrue(propsWithNullPromotions.promotions().isEmpty());

    List<FeeProperties.PromotionProperties> emptyPromos = List.of();
    assertThrows(
        IllegalArgumentException.class,
        () -> new FeeProperties(two, BigDecimal.ZERO, validMobile, validInternet, emptyPromos));
    assertThrows(IllegalArgumentException.class, () -> new FeeProperties.Mobile(overOne, one));
    assertThrows(IllegalArgumentException.class, () -> new FeeProperties.Internet(two, two, one));
    assertThrows(
        IllegalArgumentException.class,
        () -> new FeeProperties.PromotionProperties(" ", NOW, endAfterStart));
  }

  private static void assertBreakdown(
      String billerCode,
      ServiceCategory category,
      String billAmount,
      String expectedFee,
      String expectedTotal) {
    FeeBreakdown result = CALCULATOR.calculate(billerCode, category, new BigDecimal(billAmount));

    assertEquals(new BigDecimal(expectedFee), result.serviceFee());
    assertEquals(new BigDecimal(expectedTotal), result.totalAmount());
    assertEquals(new BigDecimal("0.00"), result.agentCommission());
    assertEquals(new BigDecimal(billAmount).setScale(2, RoundingMode.HALF_UP), result.billAmount());
    assertFalse(result.promotionApplied());
  }
}
