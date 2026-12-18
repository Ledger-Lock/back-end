package tech.eyadsharkawy.ledgerlock.accounts;

import java.time.Instant;
import java.util.UUID;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;

/** Full non-sensitive account profile details exposed to the account owner. */
public record AccountDetails(
    UUID id,
    AccountRole role,
    VerificationLevel verificationLevel,
    boolean active,
    boolean manuallyBlocked,
    Instant velocityBlockedUntil,
    String fullName,
    String email,
    String phoneNumber) {}
