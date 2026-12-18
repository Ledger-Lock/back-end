package tech.eyadsharkawy.ledgerlock.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Issues signed HS256 JWT access tokens containing user identity and role claims. */
@Service
public class JwtTokenService {

  /** Signed bearer token response payload returned by authentication flows. */
  public record IssuedToken(String accessToken, long expiresIn) {}

  private final JwtEncoder jwtEncoder;
  private final JwtProperties properties;
  private final Clock clock;

  JwtTokenService(JwtEncoder jwtEncoder, JwtProperties properties, Clock clock) {
    this.jwtEncoder = jwtEncoder;
    this.properties = properties;
    this.clock = clock;
  }

  /** Issues a signed JWT for the given user UUID and role using the configured TTL. */
  public IssuedToken issueToken(UUID userId, String role) {
    Instant now = Instant.now(clock);
    return issueToken(userId, role, now, now.plus(properties.ttl()));
  }

  /** Issues a signed JWT with explicit issued-at and expiration timestamps. */
  public IssuedToken issueToken(UUID userId, String role, Instant issuedAt, Instant expiresAt) {
    Objects.requireNonNull(userId, "userId must not be null");
    Objects.requireNonNull(role, "role must not be null");
    Objects.requireNonNull(issuedAt, "issuedAt must not be null");
    Objects.requireNonNull(expiresAt, "expiresAt must not be null");

    JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .subject(userId.toString())
            .claim("role", role)
            .issuedAt(issuedAt)
            .expiresAt(expiresAt)
            .build();
    String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    return new IssuedToken(token, properties.ttl().toSeconds());
    return new IssuedToken(token, Math.max(0L, Duration.between(issuedAt, expiresAt).toSeconds()));
  }
}
