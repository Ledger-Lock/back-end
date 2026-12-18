package tech.eyadsharkawy.ledgerlock.accounts;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;

/** Full non-sensitive account profile details exposed to the account owner. */
@Schema(description = "Non-sensitive account profile details for the authenticated user.")
public record AccountDetails(
    @Schema(description = "Account UUID") UUID id,
    @Schema(description = "Assigned account role") AccountRole role,
    @Schema(description = "Customer verification tier") VerificationLevel verificationLevel,
    @Schema(description = "Whether the account is active", example = "true") boolean active,
    @Schema(description = "Whether the account is manually blocked by support", example = "false")
        boolean manuallyBlocked,
    @Schema(description = "UTC timestamp until which velocity blocking is active, if any")
        Instant velocityBlockedUntil,
    @Schema(description = "Full name", example = "Eyad Sharkawy") String fullName,
    @Schema(description = "Email address", example = "eyad@example.com") String email,
    @Schema(description = "Phone number", example = "+201001234567") String phoneNumber) {}
