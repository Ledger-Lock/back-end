package tech.eyadsharkawy.ledgerlock.accounts;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;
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

  @GetMapping("/customers")
  @Operation(
      summary = "Search customer accounts for agent/ops workflows",
      description =
          "Returns up to 8 matching CUSTOMER accounts filtered by name, email, phone number, or"
              + " account ID when query has at least 2 characters (AGENT, SUPPORT, or ADMIN).")
  @ApiResponse(responseCode = "200", description = "Matching customer accounts returned")
  @ApiResponse(
      responseCode = "401",
      description = "Authentication required",
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Unauthorized\"}")))
  @ApiResponse(
      responseCode = "403",
      description = "AGENT, SUPPORT, or ADMIN role required",
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Forbidden\"}")))
  List<CustomerLookupItem> searchCustomers(
      @Parameter(description = "Search query (name, email, phone number, or ID)", example = "nadia")
          @RequestParam(required = false)
          String query) {
    if (!actorProvider.hasRole("AGENT")
        && !actorProvider.hasRole("SUPPORT")
        && !actorProvider.hasRole("ADMIN")) {
      throw new AccessDeniedException("Role AGENT, SUPPORT, or ADMIN is required");
    }
    String trimmed = query == null ? "" : query.trim();
    if (trimmed.length() < 2) {
      return List.of();
    }
    return accountsService
        .searchAccounts(trimmed, AccountRole.CUSTOMER, PageRequest.of(0, 8))
        .getContent()
        .stream()
        .map(
            d ->
                new CustomerLookupItem(
                    d.id(),
                    d.fullName(),
                    d.email(),
                    d.phoneNumber(),
                    d.verificationLevel(),
                    d.active()))
        .toList();
  }

  @Schema(description = "Lightweight customer match returned for agent and support pickers.")
  record CustomerLookupItem(
      @Schema(description = "Customer UUID") UUID id,
      @Schema(description = "Customer full name") String fullName,
      @Schema(description = "Customer email") String email,
      @Schema(description = "Customer phone number") String phoneNumber,
      @Schema(description = "Customer verification tier") VerificationLevel verificationLevel,
      @Schema(description = "Whether the customer account is active") boolean active) {}
}
