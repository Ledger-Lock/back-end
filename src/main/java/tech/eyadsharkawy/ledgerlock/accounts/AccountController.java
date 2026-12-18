package tech.eyadsharkawy.ledgerlock.accounts;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;

@RestController
@RequestMapping("/api/v1/accounts")
@Tag(name = "Accounts")
class AccountController {

  private final AccountsService accountsService;
  private final SecurityActorProvider actorProvider;

  AccountController(AccountsService accountsService, SecurityActorProvider actorProvider) {
    this.accountsService = accountsService;
    this.actorProvider = actorProvider;
  }

  @GetMapping("/me")
  AccountDetails me() {
    UUID actorId = actorProvider.requireActorId();
    return accountsService.getAccountDetails(actorId);
  }
}
