package tech.eyadsharkawy.ledgerlock.accounts;

import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
class BootstrapAdminRunner implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(BootstrapAdminRunner.class);

  private final BootstrapAdminProperties properties;
  private final AccountsService accountsService;

  BootstrapAdminRunner(BootstrapAdminProperties properties, AccountsService accountsService) {
    this.properties = properties;
    this.accountsService = accountsService;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (!properties.isConfigured()) {
      log.debug("Bootstrap admin properties are not configured; skipping startup admin bootstrap");
      return;
    }

    Optional<AccountProfile> created =
        accountsService.bootstrapAdmin(
            properties.fullName(),
            properties.email(),
            properties.phoneNumber(),
            properties.password());
    if (created.isPresent()) {
      log.info(
          "Bootstrapped default ADMIN account id={} email={}",
          created.get().id(),
          properties.email());
    } else {
      log.info("Credentialed ADMIN account already exists; skipping startup admin bootstrap");
    }
  }
}
