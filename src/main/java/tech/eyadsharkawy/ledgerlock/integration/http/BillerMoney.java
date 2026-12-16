package tech.eyadsharkawy.ledgerlock.integration.http;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Monetary conversion utilities for biller protocol boundaries (piasters and plain EGP). */
public final class BillerMoney {

  private BillerMoney() {}

  /** Converts an exact 2-decimal EGP {@link BigDecimal} amount to integer piasters. */
  public static long toPiasters(BigDecimal pounds) {
    return pounds.setScale(2, RoundingMode.UNNECESSARY).movePointRight(2).longValueExact();
  }

  /** Converts integer piasters back to a scale-2 EGP {@link BigDecimal}. */
  public static BigDecimal fromPiasters(long piasters) {
    return BigDecimal.valueOf(piasters, 2);
  }

  /** Formats an exact 2-decimal EGP {@link BigDecimal} without scientific notation. */
  public static String plain(BigDecimal amount) {
    return amount.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
  }
}
