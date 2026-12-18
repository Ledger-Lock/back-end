package tech.eyadsharkawy.ledgerlock.accounts;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "ledgerlock.wallet")
record WalletProperties(
    int defaultPageSize, int maxPageSize, BigDecimal minTopUpAmount, BigDecimal maxTopUpAmount) {

  WalletProperties {
    if (defaultPageSize < 1) {
      throw new IllegalArgumentException("ledgerlock.wallet.default-page-size must be >= 1");
    }
    if (maxPageSize < defaultPageSize) {
      throw new IllegalArgumentException(
          "ledgerlock.wallet.max-page-size must be >= default-page-size");
    }
    if (minTopUpAmount == null || minTopUpAmount.signum() <= 0) {
      throw new IllegalArgumentException("ledgerlock.wallet.min-top-up-amount must be positive");
    }
    if (maxTopUpAmount == null || maxTopUpAmount.compareTo(minTopUpAmount) < 0) {
      throw new IllegalArgumentException(
          "ledgerlock.wallet.max-top-up-amount must be >= min-top-up-amount");
    }
  }
}
