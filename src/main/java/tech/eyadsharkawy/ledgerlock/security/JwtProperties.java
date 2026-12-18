package tech.eyadsharkawy.ledgerlock.security;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Externalized JWT signing secret and token lifetime configuration. */
@ConfigurationProperties(prefix = "ledgerlock.security.jwt")
public record JwtProperties(String secret, Duration ttl) {

  private static final int MIN_SECRET_BYTES = 32;

  /** Validates that the HMAC-SHA256 signing secret and TTL are configured safely at startup. */
  public JwtProperties {
    if (secret == null || secret.isBlank()) {
      throw new IllegalArgumentException("ledgerlock.security.jwt.secret must not be blank");
    }
    if (secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
      throw new IllegalArgumentException(
          "ledgerlock.security.jwt.secret must be at least " + MIN_SECRET_BYTES + " bytes");
    }
    if (ttl == null || ttl.isNegative() || ttl.isZero()) {
      throw new IllegalArgumentException("ledgerlock.security.jwt.ttl must be positive");
    }
  }
}
