package tech.eyadsharkawy.ledgerlock.accounts;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;

class AccountCustomerLookupControllerTest {

  private final AccountsService accountsService = mock(AccountsService.class);
  private final SecurityActorProvider actorProvider = new SecurityActorProvider();
  private final MockMvc mockMvc =
      MockMvcBuilders.standaloneSetup(new AccountController(accountsService, actorProvider))
          .setControllerAdvice(new AccountsExceptionHandler())
          .build();

  @AfterEach
  void clearContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void returnsMatchingCustomersForAgentAndSupportAndAdmin() throws Exception {
    UUID customerId = UUID.randomUUID();
    AccountDetails details =
        new AccountDetails(
            customerId,
            AccountRole.CUSTOMER,
            VerificationLevel.VERIFIED,
            true,
            false,
            null,
            "Nadia Hassan",
            "nadia@example.com",
            "+201001234567");
    when(accountsService.searchAccounts(eq("nadia"), eq(AccountRole.CUSTOMER), any()))
        .thenReturn(new PageImpl<>(List.of(details), PageRequest.of(0, 8), 1));

    for (String role : List.of("ROLE_AGENT", "ROLE_SUPPORT", "ROLE_ADMIN")) {
      authenticate(UUID.randomUUID(), role);
      mockMvc
          .perform(get("/api/v1/accounts/customers").param("query", "nadia"))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$[0].id").value(customerId.toString()))
          .andExpect(jsonPath("$[0].fullName").value("Nadia Hassan"))
          .andExpect(jsonPath("$[0].phoneNumber").value("+201001234567"));
    }
  }

  @Test
  void returnsEmptyListWhenQueryIsShorterThanTwoCharacters() throws Exception {
    authenticate(UUID.randomUUID(), "ROLE_AGENT");
    mockMvc
        .perform(get("/api/v1/accounts/customers").param("query", "a"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$").isEmpty());
    verifyNoInteractions(accountsService);
  }

  @Test
  void rejectsCustomerRoleWith403() throws Exception {
    authenticate(UUID.randomUUID(), "ROLE_CUSTOMER");
    mockMvc
        .perform(get("/api/v1/accounts/customers").param("query", "nadia"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error").isNotEmpty());
    verifyNoInteractions(accountsService);
  }

  private static void authenticate(UUID actorId, String role) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                actorId.toString(), "test", List.of(() -> role)));
  }
}
