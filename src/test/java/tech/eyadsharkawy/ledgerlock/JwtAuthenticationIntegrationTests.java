package tech.eyadsharkawy.ledgerlock;

import static org.hamcrest.Matchers.greaterThan;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tech.eyadsharkawy.ledgerlock.accounts.AccountProfile;
import tech.eyadsharkawy.ledgerlock.accounts.AccountRole;
import tech.eyadsharkawy.ledgerlock.accounts.AccountsService;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;
import tech.eyadsharkawy.ledgerlock.security.JwtTokenService;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class JwtAuthenticationIntegrationTests {

  @Autowired private MockMvc mvc;
  @Autowired private AccountsService accountsService;
  @Autowired private JwtTokenService jwtTokenService;
  @Autowired private JwtDecoder jwtDecoder;
  @Autowired private SecurityActorProvider actorProvider;
  @Autowired private ObjectMapper objectMapper;

  @Test
  void registersLoginIssuesValidJwtAndRejectsBadCredentialsOrInactiveAccount() throws Exception {
    String email = "jwt-" + UUID.randomUUID() + "@example.com";
    String phone = "+2015" + Math.abs(UUID.randomUUID().getMostSignificantBits() % 100000000L);
    String password = "StrongPassword123";

    MvcResult registerResult =
        mvc.perform(
                post("/api/v1/auth/register")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "fullName": "JWT User",
                          "email": "%s",
                          "phoneNumber": "%s",
                          "password": "%s"
                        }
                        """
                            .formatted(email, phone, password)))
            .andExpect(status().isCreated())
            .andReturn();

    UUID userId =
        UUID.fromString(
            objectMapper
                .readTree(registerResult.getResponse().getContentAsString())
                .get("id")
                .asText());

    MvcResult loginResult =
        mvc.perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "email": "%s",
                          "password": "%s"
                        }
                        """
                            .formatted(email.toUpperCase(), password)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").isNotEmpty())
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.expiresIn", greaterThan(0)))
            .andReturn();

    JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
    String token = loginJson.get("accessToken").asText();
    Jwt decoded = jwtDecoder.decode(token);
    assertEquals(userId.toString(), decoded.getSubject());
    assertEquals("CUSTOMER", decoded.getClaimAsString("role"));
    assertNotNull(decoded.getIssuedAt());
    assertNotNull(decoded.getExpiresAt());

    mvc.perform(get("/api/v1/billers").header("Authorization", "Bearer " + token))
        .andExpect(status().isOk());

    mvc.perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email": "%s", "password": "WrongPassword"}
                    """
                        .formatted(email)))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.error").value("Invalid email or password"));

    mvc.perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email": "missing-%s@example.com", "password": "%s"}
                    """
                        .formatted(UUID.randomUUID(), password)))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.error").value("Invalid email or password"));

    actorProvider.runAsSystem(
        () -> accountsService.deactivateAccount(userId, "Suspended for security test"));
    mvc.perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"email": "%s", "password": "%s"}
                    """
                        .formatted(email, password)))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.error").value("Invalid email or password"));
  }

  @Test
  void rejectsMissingExpiredTamperedTokensAndWrongRoleWithJsonErrors() throws Exception {
    mvc.perform(get("/api/v1/billers"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.error").isNotEmpty());

    UUID customerId = UUID.randomUUID();
    String expiredToken =
        jwtTokenService
            .issueToken(
                customerId,
                "CUSTOMER",
                Instant.now().minusSeconds(120),
                Instant.now().minusSeconds(60))
            .accessToken();
    mvc.perform(get("/api/v1/billers").header("Authorization", "Bearer " + expiredToken))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.error").isNotEmpty());

    String validToken = jwtTokenService.issueToken(customerId, "CUSTOMER").accessToken();
    String tamperedToken = validToken.substring(0, validToken.length() - 2) + "xx";
    mvc.perform(get("/api/v1/billers").header("Authorization", "Bearer " + tamperedToken))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.error").isNotEmpty());

    actorProvider.runAsSystem(
        () -> {
          AccountProfile created =
              accountsService.registerAccount(
                  customerId, AccountRole.CUSTOMER, VerificationLevel.BASIC);
          return created;
        });
        () ->
            accountsService.registerAccount(
                customerId, AccountRole.CUSTOMER, VerificationLevel.BASIC));

    mvc.perform(get("/api/v1/admin/billers").header("Authorization", "Bearer " + validToken))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error").value("Forbidden"));

    mvc.perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"user@example.com\",\"password\":\"\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").value("Invalid request"));

    mvc.perform(
            post("/api/v1/reconciliation/reports")
                .param("billerCode", "ELECTROCO")
                .param("settlementDate", "2026-12-17")
                .header("Authorization", "Bearer " + validToken)
                .contentType(MediaType.parseMediaType("text/csv"))
                .content("payment_reference,amount,status\n"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.title").value("Forbidden"));
  }
}
