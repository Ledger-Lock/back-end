package tech.eyadsharkawy.ledgerlock.fees;

import java.time.Instant;
import java.util.Objects;

record Promotion(String billerCode, Instant startsAt, Instant endsAt) {

  Promotion {
    billerCode = validateAndNormalizeBillerCode(billerCode, startsAt, endsAt);
  }

  static String validateAndNormalizeBillerCode(
      String billerCode, Instant startsAt, Instant endsAt) {
    if (billerCode == null || billerCode.isBlank()) {
      throw new IllegalArgumentException("billerCode must not be blank");
    }
    Objects.requireNonNull(startsAt, "startsAt must not be null");
    Objects.requireNonNull(endsAt, "endsAt must not be null");
    if (!startsAt.isBefore(endsAt)) {
      throw new IllegalArgumentException("startsAt must be before endsAt");
    }
    return billerCode.trim();
  }

  boolean appliesTo(String requestedBillerCode, Instant instant) {
    return billerCode.equalsIgnoreCase(requestedBillerCode)
        && !instant.isBefore(startsAt)
        && instant.isBefore(endsAt);
  }
}
