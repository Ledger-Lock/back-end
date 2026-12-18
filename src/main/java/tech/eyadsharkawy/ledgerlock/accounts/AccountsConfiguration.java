package tech.eyadsharkawy.ledgerlock.accounts;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({WalletProperties.class, BootstrapAdminProperties.class})
class AccountsConfiguration {}
