package tech.eyadsharkawy.ledgerlock.accounts;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;

class AuthControllerTest {

  private final AccountsService accountsService = mock(AccountsService.class);
  private final MockMvc mockMvc =
      MockMvcBuilders.standaloneSetup(new AuthController(accountsService))
          .setControllerAdvice(new AccountsExceptionHandler())
          .build();

  @Test
  void registersCustomerAndReturns201WithoutPasswordFields() throws Exception {
    UUID userId = UUID.randomUUID();
    when(accountsService.registerCustomer(
            "Mando User", "mando@example.com", "+201012345678", "Secret123"))
        .thenReturn(
            new AccountProfile(
                userId, AccountRole.CUSTOMER, VerificationLevel.BASIC, true, false, null));

    mockMvc
        .perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "fullName": "Mando User",
                      "email": "mando@example.com",
                      "phoneNumber": "+201012345678",
                      "password": "Secret123"
                    }
                    """))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(userId.toString()))
        .andExpect(jsonPath("$.fullName").value("Mando User"))
        .andExpect(jsonPath("$.email").value("mando@example.com"))
        .andExpect(jsonPath("$.phoneNumber").value("+201012345678"))
        .andExpect(jsonPath("$.role").value("CUSTOMER"))
        .andExpect(jsonPath("$.verificationLevel").value("BASIC"))
        .andExpect(jsonPath("$.password").doesNotExist())
        .andExpect(jsonPath("$.passwordHash").doesNotExist());

    verify(accountsService)
        .registerCustomer("Mando User", "mando@example.com", "+201012345678", "Secret123");
  }

  @Test
  void returns400ForInvalidOrBlankRegistrationRequest() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "fullName": " ",
                      "email": "not-an-email",
                      "phoneNumber": "",
                      "password": ""
                    }
                    """))
        .andExpect(status().isBadRequest());
  }

  @Test
  void returns409WhenEmailOrPhoneAlreadyRegistered() throws Exception {
    when(accountsService.registerCustomer(anyString(), anyString(), anyString(), anyString()))
        .thenThrow(new DuplicateAccountException("Email already registered"));

    mockMvc
        .perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "fullName": "Mando User",
                      "email": "dup@example.com",
                      "phoneNumber": "+201012345678",
                      "password": "Secret123"
                    }
                    """))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").value("Email already registered"));
  }

  @Test
  void returns400ForIllegalArgumentEvenIfMessageMentionsConflictText() throws Exception {
    when(accountsService.registerCustomer(anyString(), anyString(), anyString(), anyString()))
        .thenThrow(new IllegalArgumentException("Invalid input: already registered check"));

    mockMvc
        .perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "fullName": "Mando User",
                      "email": "user@example.com",
                      "phoneNumber": "+201012345678",
                      "password": "Secret123"
                    }
                    """))
        .andExpect(status().isBadRequest());
  }
}
