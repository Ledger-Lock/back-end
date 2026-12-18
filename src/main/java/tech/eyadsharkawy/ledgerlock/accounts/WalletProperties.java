package tech.eyadsharkawy.ledgerlock.accounts;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "ledgerlock.wallet")
record WalletProperties(int defaultPageSize, int maxPageSize) {

  WalletProperties {
    if (defaultPageSize < 1) {
      throw new IllegalArgumentException("ledgerlock.wallet.default-page-size must be >= 1");
    }
    if (maxPageSize < defaultPageSize) {
      throw new IllegalArgumentException(
          "ledgerlock.wallet.max-page-size must be >= default-page-size");
    }
  }
}
