package tech.eyadsharkawy.ledgerlock.payment;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

/** Half-open instant range for one local accounting calendar day. */
record PaymentAccountingDay(Instant startInclusive, Instant endExclusive) {

  PaymentAccountingDay {
    Objects.requireNonNull(startInclusive, "startInclusive must not be null");
    Objects.requireNonNull(endExclusive, "endExclusive must not be null");
    if (!startInclusive.isBefore(endExclusive)) {
      throw new IllegalArgumentException("Accounting day must have a positive duration");
    }
  }

  static PaymentAccountingDay containing(Instant instant, ZoneId zone) {
    Objects.requireNonNull(instant, "instant must not be null");
    Objects.requireNonNull(zone, "zone must not be null");
    LocalDate date = LocalDate.ofInstant(instant, zone);
    return new PaymentAccountingDay(
        date.atStartOfDay(zone).toInstant(), date.plusDays(1).atStartOfDay(zone).toInstant());
  }
}
