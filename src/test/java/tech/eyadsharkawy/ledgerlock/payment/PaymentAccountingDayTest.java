package tech.eyadsharkawy.ledgerlock.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class PaymentAccountingDayTest {

  private static final ZoneId CAIRO_ZONE = ZoneId.of("Africa/Cairo");

  @Test
  void calculatesHalfOpenCalendarDayBoundsInConfiguredZone() {
    Instant now = Instant.parse("2026-12-17T12:00:00Z");

    PaymentAccountingDay day = PaymentAccountingDay.containing(now, CAIRO_ZONE);

    assertEquals(Instant.parse("2026-12-16T22:00:00Z"), day.startInclusive());
    assertEquals(Instant.parse("2026-12-17T22:00:00Z"), day.endExclusive());
  }

  @Test
  void handlesSpringForwardTwentyThreeHourDstDayInCairo() {
    Instant now = Instant.parse("2026-04-24T12:00:00Z");

    PaymentAccountingDay day = PaymentAccountingDay.containing(now, CAIRO_ZONE);

    assertEquals(Instant.parse("2026-04-23T22:00:00Z"), day.startInclusive());
    assertEquals(Instant.parse("2026-04-24T21:00:00Z"), day.endExclusive());
    assertEquals(Duration.ofHours(23), Duration.between(day.startInclusive(), day.endExclusive()));
  }

  @Test
  void handlesFallBackTwentyFiveHourDstDayInCairo() {
    Instant now = Instant.parse("2026-10-29T12:00:00Z");

    PaymentAccountingDay day = PaymentAccountingDay.containing(now, CAIRO_ZONE);

    assertEquals(Instant.parse("2026-10-28T21:00:00Z"), day.startInclusive());
    assertEquals(Instant.parse("2026-10-29T22:00:00Z"), day.endExclusive());
    assertEquals(Duration.ofHours(25), Duration.between(day.startInclusive(), day.endExclusive()));
  }

  @Test
  void rejectsNonPositiveAccountingDayRange() {
    Instant instant = Instant.parse("2026-12-17T00:00:00Z");
    Instant earlier = Instant.parse("2026-12-16T23:59:59Z");

    assertThrows(IllegalArgumentException.class, () -> new PaymentAccountingDay(instant, instant));
    assertThrows(IllegalArgumentException.class, () -> new PaymentAccountingDay(instant, earlier));
  }
}
