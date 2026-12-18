package tech.eyadsharkawy.ledgerlock.security;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Reads an authenticated actor identifier and roles from Spring Security's context. */
@Component
public class SecurityActorProvider {

  /** Fixed user identifier seeded for system-initiated webhooks and scheduled re-queries. */
  public static final UUID SYSTEM_ACTOR_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000001");

  private static final String ROLE_PREFIX = "ROLE_";

  /** Returns the authenticated actor UUID or fails closed when no valid identity is present. */
  public UUID requireActorId() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null || !authentication.isAuthenticated()) {
      throw new AccessDeniedException("An authenticated actor is required");
    }
    try {
      return UUID.fromString(authentication.getName());
    } catch (IllegalArgumentException exception) {
      throw new AccessDeniedException("Authenticated actor name must be a UUID", exception);
    }
  }

  /** Returns true when the current authenticated actor holds the specified LedgerLock role. */
  public boolean hasRole(String role) {
    Objects.requireNonNull(role, "role must not be null");
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    return authentication != null
        && authentication.isAuthenticated()
        && authentication.getAuthorities().stream()
            .anyMatch(authority -> authority.getAuthority().equals(ROLE_PREFIX + role));
  }

  /** Ensures the current authenticated actor has the specified LedgerLock role. */
  public void requireRole(String role) {
    Objects.requireNonNull(role, "role must not be null");
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null
        || !authentication.isAuthenticated()
        || authentication.getAuthorities().stream()
            .noneMatch(authority -> authority.getAuthority().equals(ROLE_PREFIX + role))) {
      throw new AccessDeniedException("Role " + role + " is required");
    }
  }

  /**
   * Ensures the authenticated actor either matches {@code expectedActorId} or holds at least one of
   * {@code allowedRoles}.
   */
  public void requireActorOrRole(UUID expectedActorId, String... allowedRoles) {
    Objects.requireNonNull(expectedActorId, "expectedActorId must not be null");
    Objects.requireNonNull(allowedRoles, "allowedRoles must not be null");
    UUID actorId = requireActorId();
    if (actorId.equals(expectedActorId)) {
      return;
    }
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    boolean hasAllowedRole =
        Arrays.stream(allowedRoles)
            .filter(Objects::nonNull)
            .map(role -> ROLE_PREFIX + role)
            .anyMatch(
                requiredAuthority ->
                    authentication.getAuthorities().stream()
                        .anyMatch(authority -> authority.getAuthority().equals(requiredAuthority)));
    if (!hasAllowedRole) {
      throw new AccessDeniedException("Actor is not authorized for this operation");
    }
  }

  /** Executes an action under the seeded system actor security context and restores prior state. */
  public <T> T runAsSystem(Supplier<T> action) {
    Objects.requireNonNull(action, "action must not be null");
    SecurityContext previous = SecurityContextHolder.getContext();
    SecurityContext systemContext = SecurityContextHolder.createEmptyContext();
    systemContext.setAuthentication(
        new UsernamePasswordAuthenticationToken(
            SYSTEM_ACTOR_ID.toString(), "system", List.of(() -> ROLE_PREFIX + "ADMIN")));
    SecurityContextHolder.setContext(systemContext);
    try {
      return action.get();
    } finally {
      SecurityContextHolder.setContext(previous);
    }
  }
}
