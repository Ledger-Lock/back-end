package tech.eyadsharkawy.ledgerlock.accounts;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;

class AdminAccountsControllerTest {

  private final AccountsService accountsService = mock(AccountsService.class);
  private final MockMvc mockMvc =
      MockMvcBuilders.standaloneSetup(new AdminAccountsController(accountsService))
          .setControllerAdvice(new AccountsExceptionHandler())
          .build();

  @ParameterizedTest
  @EnumSource(
      value = AccountRole.class,
      names = {"AGENT", "SUPPORT", "ADMIN"})
  void provisionsStaffAccountAndReturns201WithoutPasswordFields(AccountRole role) throws Exception {
    UUID userId = UUID.randomUUID();
    when(accountsService.provisionAccount(
            "Staff User",
            "staff@example.com",
            "+201099999999",
            "StrongPass!2026",
            role,
            "New hire"))
        .thenReturn(
            new AccountDetails(
                userId,
                role,
                VerificationLevel.VERIFIED,
                true,
                false,
                null,
                "Staff User",
                "staff@example.com",
                "+201099999999"));

    mockMvc
        .perform(
            post("/api/v1/admin/accounts")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "fullName": "Staff User",
                      "email": "staff@example.com",
                      "phoneNumber": "+201099999999",
                      "password": "StrongPass!2026",
                      "role": "%s",
                      "reason": "New hire"
                    }
                    """
                        .formatted(role.name())))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(userId.toString()))
        .andExpect(jsonPath("$.role").value(role.name()))
        .andExpect(jsonPath("$.verificationLevel").value("VERIFIED"))
        .andExpect(jsonPath("$.active").value(true))
        .andExpect(jsonPath("$.fullName").value("Staff User"))
        .andExpect(jsonPath("$.email").value("staff@example.com"))
        .andExpect(jsonPath("$.phoneNumber").value("+201099999999"))
        .andExpect(jsonPath("$.password").doesNotExist())
        .andExpect(jsonPath("$.passwordHash").doesNotExist());

    verify(accountsService)
        .provisionAccount(
            "Staff User",
            "staff@example.com",
            "+201099999999",
            "StrongPass!2026",
            role,
            "New hire");
  }

  @Test
  void returns400ForInvalidOrBlankProvisionPayload() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/admin/accounts")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "fullName": " ",
                      "email": "bad-email",
                      "phoneNumber": "",
                      "password": "",
                      "role": null,
                      "reason": " "
                    }
                    """))
        .andExpect(status().isBadRequest());

    verifyNoInteractions(accountsService);
  }

  @Test
  void returns400WhenServiceRejectsRole() throws Exception {
    when(accountsService.provisionAccount(
            anyString(), anyString(), anyString(), anyString(), any(), anyString()))
        .thenThrow(
            new IllegalArgumentException(
                "Only AGENT, SUPPORT, and ADMIN accounts can be provisioned via admin endpoint"));

    mockMvc
        .perform(
            post("/api/v1/admin/accounts")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "fullName": "Customer User",
                      "email": "cust@example.com",
                      "phoneNumber": "+201099999999",
                      "password": "StrongPass!2026",
                      "role": "CUSTOMER",
                      "reason": "Attempt customer creation"
                    }
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }

  @Test
  void returns409WhenEmailOrPhoneAlreadyRegistered() throws Exception {
    when(accountsService.provisionAccount(
            anyString(), anyString(), anyString(), anyString(), any(), anyString()))
        .thenThrow(new DuplicateAccountException("Email already registered"));

    mockMvc
        .perform(
            post("/api/v1/admin/accounts")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "fullName": "Staff User",
                      "email": "dup@example.com",
                      "phoneNumber": "+201099999999",
                      "password": "StrongPass!2026",
                      "role": "AGENT",
                      "reason": "New agent"
                    }
                    """))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value("Email already registered"));
  }

  @Test
  void returns403WhenServiceThrowsAccessDenied() throws Exception {
    when(accountsService.provisionAccount(
            anyString(), anyString(), anyString(), anyString(), any(), anyString()))
        .thenThrow(new AccessDeniedException("Role ADMIN is required"));

    mockMvc
        .perform(
            post("/api/v1/admin/accounts")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "fullName": "Staff User",
                      "email": "staff@example.com",
                      "phoneNumber": "+201099999999",
                      "password": "StrongPass!2026",
                      "role": "SUPPORT",
                      "reason": "New support"
                    }
                    """))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error").value("Role ADMIN is required"));
  }

  @Test
  void searchesAccountsWithQueryRoleAndPagination() throws Exception {
    UUID userId = UUID.randomUUID();
    AccountDetails details =
        new AccountDetails(
            userId,
            AccountRole.CUSTOMER,
            VerificationLevel.BASIC,
            true,
            false,
            null,
            "Alice Customer",
            "alice@example.com",
            "+201011112222");
    when(accountsService.searchAccounts("alice", AccountRole.CUSTOMER, PageRequest.of(0, 10)))
        .thenReturn(new PageImpl<>(List.of(details), PageRequest.of(0, 10), 1));

    mockMvc
        .perform(
            get("/api/v1/admin/accounts")
                .param("query", "alice")
                .param("role", "CUSTOMER")
                .param("page", "0")
                .param("size", "10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0].id").value(userId.toString()))
        .andExpect(jsonPath("$.items[0].email").value("alice@example.com"))
        .andExpect(jsonPath("$.page").value(0))
        .andExpect(jsonPath("$.size").value(10))
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.totalPages").value(1));
  }

  @Test
  void getsSingleAccountDetailsAndReturns404WhenMissing() throws Exception {
    UUID userId = UUID.randomUUID();
    UUID missingId = UUID.randomUUID();
    when(accountsService.getAccountDetails(userId))
        .thenReturn(
            new AccountDetails(
                userId,
                AccountRole.CUSTOMER,
                VerificationLevel.VERIFIED,
                true,
                false,
                null,
                "Nadia Hassan",
                "nadia@example.com",
                "+201001234567"));
    when(accountsService.getAccountDetails(missingId))
        .thenThrow(new NoSuchElementException("Account not found: " + missingId));

    mockMvc
        .perform(get("/api/v1/admin/accounts/{userId}", userId))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(userId.toString()))
        .andExpect(jsonPath("$.fullName").value("Nadia Hassan"))
        .andExpect(jsonPath("$.email").value("nadia@example.com"));

    mockMvc
        .perform(get("/api/v1/admin/accounts/{userId}", missingId))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }
}
