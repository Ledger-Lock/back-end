package tech.eyadsharkawy.ledgerlock.security;

import java.util.Objects;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Reads an authenticated actor identifier and roles from Spring Security's context. */
@Component
public class SecurityActorProvider {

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

  /** Ensures the current authenticated actor has the specified LedgerLock role. */
  public void requireRole(String role) {
    Objects.requireNonNull(role, "role must not be null");
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null
        || !authentication.isAuthenticated()
        || authentication.getAuthorities().stream()
            .noneMatch(authority -> authority.getAuthority().equals("ROLE_" + role))) {
      throw new AccessDeniedException("Role " + role + " is required");
    }
  }
}
