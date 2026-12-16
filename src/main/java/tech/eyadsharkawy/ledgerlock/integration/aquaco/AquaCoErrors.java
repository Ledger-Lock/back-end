package tech.eyadsharkawy.ledgerlock.integration.aquaco;

import java.util.Map;

final class AquaCoErrors {

  private static final Map<String, String> MESSAGES =
      Map.of(
          "AQ-101", "The customer number was not found",
          "AQ-102", "The amount is higher than the bill amount",
          "AQ-103", "This bill has already been paid",
          "AQ-500", "The water company had an internal error");

  private AquaCoErrors() {}

  static String friendly(String code, String fallback) {
    String defaultMessage = fallback != null ? fallback : "The water company refused the payment";
    return MESSAGES.getOrDefault(code, defaultMessage);
  }

  static boolean isServerSide(String code) {
    return code != null && code.startsWith("AQ-5");
  }
}
