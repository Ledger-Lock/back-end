package tech.eyadsharkawy.ledgerlock.accounts;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;

@RestController
@RequestMapping("/api/v1/accounts")
@Tag(
    name = "Accounts",
    description =
        "Inspect authenticated account details and perform support/admin account lifecycle"
            + " actions.")
class AccountController {

  private static final String MEDIA_JSON = "application/json";

  private final AccountsService accountsService;
  private final SecurityActorProvider actorProvider;

  AccountController(AccountsService accountsService, SecurityActorProvider actorProvider) {
    this.accountsService = accountsService;
    this.actorProvider = actorProvider;
  }

  @GetMapping("/me")
  @Operation(
      summary = "Get current account details",
      description =
          "Returns non-sensitive profile, role, verification tier, and block status for the"
              + " authenticated user.")
  @ApiResponse(responseCode = "200", description = "Account details retrieved")
  @ApiResponse(
      responseCode = "401",
      description = "Authentication required",
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Unauthorized\"}")))
  @ApiResponse(
      responseCode = "404",
      description = "Account not found",
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Account not found\"}")))
  AccountDetails me() {
    UUID actorId = actorProvider.requireActorId();
    return accountsService.getAccountDetails(actorId);
  }
}
