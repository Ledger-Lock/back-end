package tech.eyadsharkawy.ledgerlock.accounts;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/accounts")
@Tag(
    name = "Accounts",
    description =
        "Inspect authenticated account details and perform support/admin account lifecycle"
            + " actions.")
class AdminAccountsController {

  private static final String MEDIA_JSON = "application/json";
  private static final String DESC_USER_ID = "Target account UUID";
  private static final String DESC_VALIDATION_ERROR = "Invalid request or blank reason";
  private static final String DESC_UNAUTHORIZED = "Authentication required";
  private static final String DESC_FORBIDDEN_SUPPORT_OR_ADMIN = "SUPPORT or ADMIN role required";
  private static final String DESC_FORBIDDEN_SUPPORT = "SUPPORT role required";
  private static final String DESC_FORBIDDEN_ADMIN = "ADMIN role required";
  private static final String DESC_NOT_FOUND = "Target account not found";

  private final AccountsService accountsService;

  AdminAccountsController(AccountsService accountsService) {
    this.accountsService = accountsService;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Provision staff or admin account",
      description =
          "Provisions a VERIFIED AGENT, SUPPORT, or ADMIN account with login credentials and a"
              + " zero-balance EGP wallet (ADMIN only), and records an audit log entry.")
  @ApiResponse(responseCode = "201", description = "Account provisioned")
  @ApiResponse(
      responseCode = "400",
      description = "Invalid provisioning payload, unsupported role, or blank reason",
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Invalid request\"}")))
  @ApiResponse(
      responseCode = "401",
      description = DESC_UNAUTHORIZED,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Unauthorized\"}")))
  @ApiResponse(
      responseCode = "403",
      description = DESC_FORBIDDEN_ADMIN,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Forbidden\"}")))
  @ApiResponse(
      responseCode = "409",
      description = "Email or phone number already registered",
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema =
                  @Schema(type = "object", example = "{\"error\":\"Email already registered\"}")))
  AccountDetails provision(@Valid @RequestBody ProvisionAccountRequest request) {
    return accountsService.provisionAccount(
        request.fullName(),
        request.email(),
        request.phoneNumber(),
        request.password(),
        request.role(),
        request.reason().trim());
  }

  @PostMapping("/{userId}/verification-upgrade")
  @Operation(
      summary = "Upgrade account verification level",
      description =
          "Upgrades an account's verification tier to VERIFIED (SUPPORT or ADMIN) and records an"
              + " audit log entry.")
  @ApiResponse(responseCode = "200", description = "Verification level upgraded")
  @ApiResponse(
      responseCode = "400",
      description = DESC_VALIDATION_ERROR,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Invalid request\"}")))
  @ApiResponse(
      responseCode = "401",
      description = DESC_UNAUTHORIZED,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Unauthorized\"}")))
  @ApiResponse(
      responseCode = "403",
      description = DESC_FORBIDDEN_SUPPORT_OR_ADMIN,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Forbidden\"}")))
  @ApiResponse(
      responseCode = "404",
      description = DESC_NOT_FOUND,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Account not found\"}")))
  AccountProfile upgradeVerification(
      @Parameter(description = DESC_USER_ID) @PathVariable UUID userId,
      @Valid @RequestBody ReasonRequest request) {
    return accountsService.upgradeVerification(userId, request.reason().trim());
  }

  @PostMapping("/{userId}/activate")
  @Operation(
      summary = "Activate account",
      description = "Marks an account as active (SUPPORT or ADMIN) and records an audit log entry.")
  @ApiResponse(responseCode = "200", description = "Account activated")
  @ApiResponse(
      responseCode = "400",
      description = DESC_VALIDATION_ERROR,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Invalid request\"}")))
  @ApiResponse(
      responseCode = "401",
      description = DESC_UNAUTHORIZED,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Unauthorized\"}")))
  @ApiResponse(
      responseCode = "403",
      description = DESC_FORBIDDEN_SUPPORT_OR_ADMIN,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Forbidden\"}")))
  @ApiResponse(
      responseCode = "404",
      description = DESC_NOT_FOUND,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Account not found\"}")))
  AccountProfile activate(
      @Parameter(description = DESC_USER_ID) @PathVariable UUID userId,
      @Valid @RequestBody ReasonRequest request) {
    return accountsService.activateAccount(userId, request.reason().trim());
  }

  @PostMapping("/{userId}/deactivate")
  @Operation(
      summary = "Deactivate account",
      description =
          "Marks an account as inactive (SUPPORT or ADMIN) and records an audit log entry.")
  @ApiResponse(responseCode = "200", description = "Account deactivated")
  @ApiResponse(
      responseCode = "400",
      description = DESC_VALIDATION_ERROR,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Invalid request\"}")))
  @ApiResponse(
      responseCode = "401",
      description = DESC_UNAUTHORIZED,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Unauthorized\"}")))
  @ApiResponse(
      responseCode = "403",
      description = DESC_FORBIDDEN_SUPPORT_OR_ADMIN,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Forbidden\"}")))
  @ApiResponse(
      responseCode = "404",
      description = DESC_NOT_FOUND,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Account not found\"}")))
  AccountProfile deactivate(
      @Parameter(description = DESC_USER_ID) @PathVariable UUID userId,
      @Valid @RequestBody ReasonRequest request) {
    return accountsService.deactivateAccount(userId, request.reason().trim());
  }

  @PostMapping("/{userId}/block")
  @Operation(
      summary = "Manually block account",
      description =
          "Applies a manual fraud/compliance block to an account (SUPPORT only) and records an"
              + " audit log entry.")
  @ApiResponse(responseCode = "200", description = "Account manually blocked")
  @ApiResponse(
      responseCode = "400",
      description = DESC_VALIDATION_ERROR,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Invalid request\"}")))
  @ApiResponse(
      responseCode = "401",
      description = DESC_UNAUTHORIZED,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Unauthorized\"}")))
  @ApiResponse(
      responseCode = "403",
      description = DESC_FORBIDDEN_SUPPORT,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Forbidden\"}")))
  @ApiResponse(
      responseCode = "404",
      description = DESC_NOT_FOUND,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Account not found\"}")))
  AccountProfile block(
      @Parameter(description = DESC_USER_ID) @PathVariable UUID userId,
      @Valid @RequestBody ReasonRequest request) {
    return accountsService.setManualBlock(userId, true, request.reason().trim());
  }

  @PostMapping("/{userId}/unblock")
  @Operation(
      summary = "Remove manual account block",
      description =
          "Clears a manual fraud/compliance block on an account (SUPPORT only) and records an"
              + " audit log entry.")
  @ApiResponse(responseCode = "200", description = "Manual block removed")
  @ApiResponse(
      responseCode = "400",
      description = DESC_VALIDATION_ERROR,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Invalid request\"}")))
  @ApiResponse(
      responseCode = "401",
      description = DESC_UNAUTHORIZED,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Unauthorized\"}")))
  @ApiResponse(
      responseCode = "403",
      description = DESC_FORBIDDEN_SUPPORT,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Forbidden\"}")))
  @ApiResponse(
      responseCode = "404",
      description = DESC_NOT_FOUND,
      content =
          @Content(
              mediaType = MEDIA_JSON,
              schema = @Schema(type = "object", example = "{\"error\":\"Account not found\"}")))
  AccountProfile unblock(
      @Parameter(description = DESC_USER_ID) @PathVariable UUID userId,
      @Valid @RequestBody ReasonRequest request) {
    return accountsService.setManualBlock(userId, false, request.reason().trim());
  }

  @Schema(description = "Request payload for ADMIN-only provisioning of staff or admin accounts.")
  record ProvisionAccountRequest(
      @Schema(description = "Account holder full name", example = "Ops Agent")
          @NotBlank @Size(max = 255) String fullName,
      @Schema(description = "Unique email address", example = "agent@ledgerlock.dev")
          @NotBlank @Email @Size(max = 255) String email,
      @Schema(description = "Unique phone number", example = "+201001112233")
          @NotBlank @Size(max = 32) String phoneNumber,
      @Schema(description = "Initial account password", example = "StrongPass!2026") @NotBlank String password,
      @Schema(description = "Staff role to assign (AGENT, SUPPORT, or ADMIN)", example = "AGENT")
          @NotNull AccountRole role,
      @Schema(
              description = "Non-blank audit reason recorded in audit_logs",
              example = "Onboarded regional cash-in agent")
          @NotBlank @Size(max = 500) String reason) {}

  @Schema(description = "Audit reason payload for administrative account mutations.")
  record ReasonRequest(
      @Schema(
              description = "Non-blank audit reason recorded in audit_logs",
              example = "KYC documents verified by support")
          @NotBlank @Size(max = 500) String reason) {}
}
