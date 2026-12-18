package tech.eyadsharkawy.ledgerlock.accounts;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/accounts")
@Tag(name = "Accounts")
class AdminAccountsController {

  private final AccountsService accountsService;

  AdminAccountsController(AccountsService accountsService) {
    this.accountsService = accountsService;
  }

  @PostMapping("/{userId}/verification-upgrade")
  AccountProfile upgradeVerification(
      @PathVariable UUID userId, @Valid @RequestBody ReasonRequest request) {
    return accountsService.upgradeVerification(userId, request.reason().trim());
  }

  @PostMapping("/{userId}/activate")
  AccountProfile activate(@PathVariable UUID userId, @Valid @RequestBody ReasonRequest request) {
    return accountsService.activateAccount(userId, request.reason().trim());
  }

  @PostMapping("/{userId}/deactivate")
  AccountProfile deactivate(@PathVariable UUID userId, @Valid @RequestBody ReasonRequest request) {
    return accountsService.deactivateAccount(userId, request.reason().trim());
  }

  @PostMapping("/{userId}/block")
  AccountProfile block(@PathVariable UUID userId, @Valid @RequestBody ReasonRequest request) {
    return accountsService.setManualBlock(userId, true, request.reason().trim());
  }

  @PostMapping("/{userId}/unblock")
  AccountProfile unblock(@PathVariable UUID userId, @Valid @RequestBody ReasonRequest request) {
    return accountsService.setManualBlock(userId, false, request.reason().trim());
  }

  record ReasonRequest(@NotBlank @Size(max = 500) String reason) {}
}
