package tech.eyadsharkawy.ledgerlock.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Opt-in non-production filter binding {@code X-Actor-Id} and {@code X-Actor-Role} headers for
 * local load testing when JWT authentication is handled externally or disabled.
 */
@Component
@Profile("!prod")
@ConditionalOnProperty(
    name = "ledgerlock.security.dev-header-auth-enabled",
    havingValue = "true",
    matchIfMissing = false)
public class DevActorHeaderFilter extends OncePerRequestFilter {

  private static final String HEADER_ACTOR_ID = "X-Actor-Id";
  private static final String HEADER_ACTOR_ROLE = "X-Actor-Role";
  private static final Set<String> ALLOWED_ROLES = Set.of("CUSTOMER", "AGENT", "SUPPORT", "ADMIN");

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    if (SecurityContextHolder.getContext().getAuthentication() != null) {
      filterChain.doFilter(request, response);
      return;
    }

    String rawActorId = request.getHeader(HEADER_ACTOR_ID);
    String rawRole = request.getHeader(HEADER_ACTOR_ROLE);
    UUID actorId = parseUuid(rawActorId);
    String role = normalizeRole(rawRole);
    if (actorId == null || role == null) {
      filterChain.doFilter(request, response);
      return;
    }

    SecurityContext previous = SecurityContextHolder.getContext();
    SecurityContext context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(
        new UsernamePasswordAuthenticationToken(
            actorId.toString(), "dev-header", List.of(() -> "ROLE_" + role)));
    SecurityContextHolder.setContext(context);
    try {
      filterChain.doFilter(request, response);
    } finally {
      SecurityContextHolder.setContext(previous);
    }
  }

  private static UUID parseUuid(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return UUID.fromString(value.trim());
    } catch (IllegalArgumentException ex) {
      return null;
    }
  }

  private static String normalizeRole(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    String normalized = value.trim().toUpperCase(Locale.ROOT);
    return ALLOWED_ROLES.contains(normalized) ? normalized : null;
  }
}
