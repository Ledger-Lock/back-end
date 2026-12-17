package tech.eyadsharkawy.ledgerlock.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import jakarta.servlet.FilterChain;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

class DevActorHeaderFilterTest {

  @AfterEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void bindsValidActorHeadersDuringRequestAndClearsAfterward() throws Exception {
    DevActorHeaderFilter filter = new DevActorHeaderFilter();
    UUID actorId = UUID.randomUUID();
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader("X-Actor-Id", actorId.toString());
    request.addHeader("X-Actor-Role", "customer");
    MockHttpServletResponse response = new MockHttpServletResponse();

    FilterChain chain =
        (req, res) -> {
          Authentication auth = SecurityContextHolder.getContext().getAuthentication();
          assertEquals(actorId.toString(), auth.getName());
          assertEquals("ROLE_CUSTOMER", auth.getAuthorities().iterator().next().getAuthority());
        };

    filter.doFilter(request, response, chain);
    assertNull(SecurityContextHolder.getContext().getAuthentication());
  }

  @Test
  void ignoresInvalidUuidOrUnknownRole() throws Exception {
    DevActorHeaderFilter filter = new DevActorHeaderFilter();
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader("X-Actor-Id", "not-a-uuid");
    request.addHeader("X-Actor-Role", "CUSTOMER");

    filter.doFilter(
        request,
        new MockHttpServletResponse(),
        (req, res) -> assertNull(SecurityContextHolder.getContext().getAuthentication()));

    MockHttpServletRequest badRoleRequest = new MockHttpServletRequest();
    badRoleRequest.addHeader("X-Actor-Id", UUID.randomUUID().toString());
    badRoleRequest.addHeader("X-Actor-Role", "SUPERUSER");
    filter.doFilter(
        badRoleRequest,
        new MockHttpServletResponse(),
        (req, res) -> assertNull(SecurityContextHolder.getContext().getAuthentication()));
  }
}
