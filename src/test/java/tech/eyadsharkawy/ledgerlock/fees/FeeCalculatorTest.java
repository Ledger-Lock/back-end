package tech.eyadsharkawy.ledgerlock.fees;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class FeeCalculatorTest {

  private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final FeeCalculator CALCULATOR =
      new FeeCalculator(
          List.of(
              new FixedFeeStrategy(new BigDecimal("2.50")),
              new PercentageWithMinimumFeeStrategy(new BigDecimal("0.015"), new BigDecimal("1.00")),
              new TieredInternetFeeStrategy(
                  new BigDecimal("100.00"), new BigDecimal("2.00"), new BigDecimal("4.00"))),
          new PromotionService(List.of()),
          CLOCK);

  @Test
  void calculatesFixedFeeForElectricityAndWater() {
    assertBreakdown("ELECTRICITY", ServiceCategory.ELECTRICITY, "75", "2.50", "77.50");
    assertBreakdown("WATER", ServiceCategory.WATER, "75", "2.50", "77.50");
  }

  @Test
  void calculatesMobilePercentageAndMinimumWithHalfUpRounding() {
    assertBreakdown("MOBILE", ServiceCategory.MOBILE, "20", "1.00", "21.00");
    assertBreakdown("MOBILE", ServiceCategory.MOBILE, "101", "1.52", "102.52");
  }

  @Test
  void appliesInternetTierAtAndAboveConfiguredThreshold() {
    assertBreakdown("ISP", ServiceCategory.INTERNET, "100.00", "2.00", "102.00");
    assertBreakdown("ISP", ServiceCategory.INTERNET, "100.01", "4.00", "104.01");
  }

  @Test
  void activePromotionWaivesFeeOnlyForMatchingBillerAndWindow() {
    PromotionService promotions =
        new PromotionService(List.of(new Promotion("ELEC-01", NOW, NOW.plusSeconds(60))));
    FeeCalculator calculator =
        new FeeCalculator(List.of(new FixedFeeStrategy(new BigDecimal("2.50"))), promotions, CLOCK);

    FeeBreakdown result =
        calculator.calculate("elec-01", ServiceCategory.ELECTRICITY, new BigDecimal("50.00"));

    assertEquals(new BigDecimal("0.00"), result.serviceFee());
    assertEquals(new BigDecimal("50.00"), result.totalAmount());
    assertTrue(result.promotionApplied());
  }

  @Test
  void promotionEndIsExclusive() {
    PromotionService promotions =
        new PromotionService(List.of(new Promotion("ELEC-01", NOW.minusSeconds(60), NOW)));
    FeeCalculator calculator =
        new FeeCalculator(List.of(new FixedFeeStrategy(new BigDecimal("2.50"))), promotions, CLOCK);

    FeeBreakdown result =
        calculator.calculate("ELEC-01", ServiceCategory.ELECTRICITY, new BigDecimal("50.00"));

    assertEquals(new BigDecimal("2.50"), result.serviceFee());
    assertFalse(result.promotionApplied());
  }

  @Test
  void activePromotionDoesNotAffectAnotherBiller() {
    PromotionService promotions =
        new PromotionService(
            List.of(new Promotion("ELEC-01", NOW.minusSeconds(60), NOW.plusSeconds(60))));
    FeeCalculator calculator =
        new FeeCalculator(List.of(new FixedFeeStrategy(new BigDecimal("2.50"))), promotions, CLOCK);

    FeeBreakdown result =
        calculator.calculate("ELEC-02", ServiceCategory.ELECTRICITY, new BigDecimal("50.00"));

    assertEquals(new BigDecimal("2.50"), result.serviceFee());
    assertFalse(result.promotionApplied());
  }

  @Test
  void rejectsInvalidAmountsAndBillerCodes() {
    assertThrows(
        IllegalArgumentException.class,
        () -> CALCULATOR.calculate("MOBILE", ServiceCategory.MOBILE, new BigDecimal("-1")));
    assertThrows(
        IllegalArgumentException.class,
        () -> CALCULATOR.calculate("MOBILE", ServiceCategory.MOBILE, BigDecimal.ZERO));
    assertThrows(
        IllegalArgumentException.class,
        () -> CALCULATOR.calculate(" ", ServiceCategory.INTERNET, BigDecimal.ONE));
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
    assertEquals(new BigDecimal(billAmount).setScale(2), result.billAmount());
    assertFalse(result.promotionApplied());
  }
}
