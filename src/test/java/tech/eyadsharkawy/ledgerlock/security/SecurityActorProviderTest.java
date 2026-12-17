package tech.eyadsharkawy.ledgerlock.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class SecurityActorProviderTest {

  private final SecurityActorProvider actorProvider = new SecurityActorProvider();

  @AfterEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void requireActorOrRoleAllowsMatchingActorOrAllowedRoleAndRejectsOthers() {
    UUID ownerId = UUID.randomUUID();
    UUID otherId = UUID.randomUUID();

    assertThrows(
        AccessDeniedException.class,
        () -> actorProvider.requireActorOrRole(ownerId, "ADMIN", "SUPPORT"));

    authenticate(ownerId, "ROLE_CUSTOMER");
    actorProvider.requireActorOrRole(ownerId, "ADMIN", "SUPPORT");

    authenticate(otherId, "ROLE_SUPPORT");
    actorProvider.requireActorOrRole(ownerId, "ADMIN", "SUPPORT");

    authenticate(otherId, "ROLE_CUSTOMER");
    assertThrows(
        AccessDeniedException.class,
        () -> actorProvider.requireActorOrRole(ownerId, "ADMIN", "SUPPORT"));
  }

  @Test
  void runAsSystemBindsSystemActorAndRestoresPreviousContext() {
    UUID callerId = UUID.randomUUID();
    authenticate(callerId, "ROLE_CUSTOMER");

    UUID insideId = actorProvider.runAsSystem(actorProvider::requireActorId);
    assertEquals(SecurityActorProvider.SYSTEM_ACTOR_ID, insideId);
    assertEquals(callerId, actorProvider.requireActorId());

    SecurityContextHolder.clearContext();
    assertThrows(
        IllegalStateException.class,
        () ->
            actorProvider.runAsSystem(
                () -> {
                  throw new IllegalStateException("boom");
                }));
    assertNull(SecurityContextHolder.getContext().getAuthentication());
  }

  private static void authenticate(UUID actorId, String role) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                actorId.toString(), "test", List.of(() -> role)));
  }
}
