package tech.eyadsharkawy.ledgerlock.accounts;

import java.time.Instant;
import java.util.UUID;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;

/** Public account information needed by payment and fraud modules. */
public record AccountProfile(
    UUID id,
    AccountRole role,
    VerificationLevel verificationLevel,
    boolean active,
    boolean manuallyBlocked,
    Instant velocityBlockedUntil) {}
