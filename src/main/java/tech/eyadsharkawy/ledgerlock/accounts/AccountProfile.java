package tech.eyadsharkawy.ledgerlock.accounts;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;

/** Public account information needed by payment and fraud modules. */
@Schema(description = "Account profile summary and status flags.")
public record AccountProfile(
    @Schema(description = "Account UUID") UUID id,
    @Schema(description = "Assigned account role") AccountRole role,
    @Schema(description = "Customer verification tier") VerificationLevel verificationLevel,
    @Schema(description = "Whether the account is active", example = "true") boolean active,
    @Schema(description = "Whether the account is manually blocked by support", example = "false")
        boolean manuallyBlocked,
    @Schema(description = "UTC timestamp until which velocity blocking is active, if any")
        Instant velocityBlockedUntil) {}
