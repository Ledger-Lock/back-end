package tech.eyadsharkawy.ledgerlock;

import java.util.UUID;
import org.springframework.stereotype.Component;
import tech.eyadsharkawy.ledgerlock.security.JwtTokenService;

@Component
public class TestAuth {

  private final JwtTokenService jwtTokenService;

  TestAuth(JwtTokenService jwtTokenService) {
    this.jwtTokenService = jwtTokenService;
  }

  public String bearer(UUID userId, String role) {
    return "Bearer " + jwtTokenService.issueToken(userId, role).accessToken();
  }
}
