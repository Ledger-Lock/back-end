package tech.eyadsharkawy.ledgerlock.testsupport;

import java.util.UUID;
import org.springframework.stereotype.Component;
import tech.eyadsharkawy.ledgerlock.security.JwtTokenService;

/** Shared test helper for issuing JWT bearer tokens across test packages. */
@Component
public class TestAuth {

  private final JwtTokenService jwtTokenService;

  /** Creates a token helper backed by {@link JwtTokenService}. */
  public TestAuth(JwtTokenService jwtTokenService) {
    this.jwtTokenService = jwtTokenService;
  }

  /** Issues an Authorization header value for the given user and role. */
  public String bearer(UUID userId, String role) {
    return "Bearer " + jwtTokenService.issueToken(userId, role).accessToken();
  }
}
