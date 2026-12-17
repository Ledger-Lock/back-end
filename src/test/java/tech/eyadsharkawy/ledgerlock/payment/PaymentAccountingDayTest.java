package tech.eyadsharkawy.ledgerlock.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class PaymentAccountingDayTest {

  @Test
  void calculatesHalfOpenCalendarDayBoundsInConfiguredZone() {
    Instant now = Instant.parse("2026-12-17T12:00:00Z");

    PaymentAccountingDay day = PaymentAccountingDay.containing(now, ZoneId.of("Africa/Cairo"));

    assertEquals(Instant.parse("2026-12-16T22:00:00Z"), day.startInclusive());
    assertEquals(Instant.parse("2026-12-17T22:00:00Z"), day.endExclusive());
  }
}
