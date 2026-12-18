package tech.eyadsharkawy.ledgerlock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tech.eyadsharkawy.ledgerlock.accounts.AccountProfile;
import tech.eyadsharkawy.ledgerlock.accounts.AccountRole;
import tech.eyadsharkawy.ledgerlock.accounts.AccountsService;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;
import tech.eyadsharkawy.ledgerlock.fraud.FraudCheckChain;
import tech.eyadsharkawy.ledgerlock.fraud.FraudRejection;
import tech.eyadsharkawy.ledgerlock.fraud.PaymentRiskContext;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AccountEndpointsControllerTest {

  @Autowired private MockMvc mvc;
  @Autowired private AccountsService accountsService;
  @Autowired private FraudCheckChain fraudCheckChain;
  @Autowired private TestAuth testAuth;
  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void getMyAccountReturnsFullProfileWithoutPasswordHash() throws Exception {
    AccountProfile profile =
        accountsService.registerCustomer(
            "Lojyn Customer",
            "lojyn-" + UUID.randomUUID() + "@example.com",
            "+2010" + Math.abs(UUID.randomUUID().getMostSignificantBits() % 100000000L),
            "SecretPass123!");
    String token = testAuth.bearer(profile.id(), "CUSTOMER");

    MvcResult result =
        mvc.perform(get("/api/v1/accounts/me").header("Authorization", token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(profile.id().toString()))
            .andExpect(jsonPath("$.role").value("CUSTOMER"))
            .andExpect(jsonPath("$.verificationLevel").value("BASIC"))
            .andExpect(jsonPath("$.active").value(true))
            .andExpect(jsonPath("$.manuallyBlocked").value(false))
            .andExpect(jsonPath("$.fullName").value("Lojyn Customer"))
            .andExpect(jsonPath("$.email").isNotEmpty())
            .andExpect(jsonPath("$.phoneNumber").isNotEmpty())
            .andExpect(jsonPath("$.passwordHash").doesNotExist())
            .andExpect(jsonPath("$.password_hash").doesNotExist())
            .andReturn();

    assertThat(result.getResponse().getContentAsString()).doesNotContain("SecretPass123!");
  }

  @Test
  void verificationUpgradeLifecycleEnforcesRolesConflict404AuditAnd30kDailyLimit()
      throws Exception {
    UUID customerId = UUID.randomUUID();
    UUID supportId = UUID.randomUUID();
    UUID unknownId = UUID.randomUUID();
    registerAsSystem(customerId, AccountRole.CUSTOMER);
    registerAsSystem(supportId, AccountRole.SUPPORT);

    String customerToken = testAuth.bearer(customerId, "CUSTOMER");
    String supportToken = testAuth.bearer(supportId, "SUPPORT");

    // Verify BASIC daily limit rejects 5,500 EGP (4,500 spent + 1,000 new)
    AccountProfile beforeUpgrade = accountsService.getAccount(customerId);
    Optional<FraudRejection> basicCheck =
        fraudCheckChain.evaluate(
            new PaymentRiskContext(
                customerId,
                new BigDecimal("1000.00"),
                new BigDecimal("4500.00"),
                0,
                beforeUpgrade.verificationLevel(),
                beforeUpgrade.active(),
                beforeUpgrade.manuallyBlocked(),
                beforeUpgrade.velocityBlockedUntil(),
                Instant.now(),
                null));
    assertThat(basicCheck).isPresent();

    // CUSTOMER forbidden -> 403
    mvc.perform(
            post("/api/v1/admin/accounts/{userId}/verification-upgrade", customerId)
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"Self upgrade\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error").isNotEmpty());

    // Blank reason -> 400
    mvc.perform(
            post("/api/v1/admin/accounts/{userId}/verification-upgrade", customerId)
                .header("Authorization", supportToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"   \"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());

    // SUPPORT upgrades BASIC -> VERIFIED -> 200
    mvc.perform(
            post("/api/v1/admin/accounts/{userId}/verification-upgrade", customerId)
                .header("Authorization", supportToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"National ID verified\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(customerId.toString()))
        .andExpect(jsonPath("$.verificationLevel").value("VERIFIED"));

    Integer auditCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM audit_logs WHERE entity_id = ? AND actor_id = ? AND action = 'ACCOUNT_VERIFICATION_UPGRADED' AND reason = ?",
            Integer.class,
            customerId.toString(),
            supportId,
            "National ID verified");
    assertThat(auditCount).isEqualTo(1);

    // Next fraud check reads VERIFIED and allows up to 30,000 EGP daily limit
    AccountProfile afterUpgrade = accountsService.getAccount(customerId);
    Optional<FraudRejection> verifiedCheck =
        fraudCheckChain.evaluate(
            new PaymentRiskContext(
                customerId,
                new BigDecimal("5000.00"),
                new BigDecimal("25000.00"),
                0,
                afterUpgrade.verificationLevel(),
                afterUpgrade.active(),
                afterUpgrade.manuallyBlocked(),
                afterUpgrade.velocityBlockedUntil(),
                Instant.now(),
                null));
    assertThat(verifiedCheck).isEmpty();

    // Redundant upgrade -> 409
    mvc.perform(
            post("/api/v1/admin/accounts/{userId}/verification-upgrade", customerId)
                .header("Authorization", supportToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"Duplicate upgrade\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").isNotEmpty());

    // Unknown user -> 404
    mvc.perform(
            post("/api/v1/admin/accounts/{userId}/verification-upgrade", unknownId)
                .header("Authorization", supportToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"Missing user\"}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }

  @Test
  void activateAndDeactivateEndpointsEnforceRolesAndWriteAuditRecords() throws Exception {
    UUID customerId = UUID.randomUUID();
    UUID adminId = UUID.randomUUID();
    UUID supportId = UUID.randomUUID();
    UUID unknownId = UUID.randomUUID();
    registerAsSystem(customerId, AccountRole.CUSTOMER);
    registerAsSystem(adminId, AccountRole.ADMIN);
    registerAsSystem(supportId, AccountRole.SUPPORT);

    String customerToken = testAuth.bearer(customerId, "CUSTOMER");
    String adminToken = testAuth.bearer(adminId, "ADMIN");
    String supportToken = testAuth.bearer(supportId, "SUPPORT");

    mvc.perform(
            post("/api/v1/admin/accounts/{userId}/deactivate", customerId)
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"Not allowed\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mvc.perform(
            post("/api/v1/admin/accounts/{userId}/activate", customerId)
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"Not allowed\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mvc.perform(
            post("/api/v1/admin/accounts/{userId}/deactivate", customerId)
                .header("Authorization", supportToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"Support hold\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(false));

    mvc.perform(
            post("/api/v1/admin/accounts/{userId}/activate", customerId)
                .header("Authorization", supportToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"Support cleared\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(true));

    mvc.perform(
            post("/api/v1/admin/accounts/{userId}/deactivate", customerId)
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"Compliance hold\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(false));

    mvc.perform(
            post("/api/v1/admin/accounts/{userId}/activate", customerId)
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"Compliance cleared\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.active").value(true));

    Integer deactivateAudits =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM audit_logs WHERE entity_id = ? AND actor_id = ? AND action = 'ACCOUNT_DEACTIVATED' AND reason = ?",
            Integer.class,
            customerId.toString(),
            adminId,
            "Compliance hold");
    Integer activateAudits =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM audit_logs WHERE entity_id = ? AND actor_id = ? AND action = 'ACCOUNT_ACTIVATED' AND reason = ?",
            Integer.class,
            customerId.toString(),
            adminId,
            "Compliance cleared");
    assertThat(deactivateAudits).isEqualTo(1);
    assertThat(activateAudits).isEqualTo(1);

    mvc.perform(
            post("/api/v1/admin/accounts/{userId}/activate", unknownId)
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"Missing\"}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }

  @Test
  void blockAndUnblockEndpointsRequireSupportOnlyAndWriteAuditRecords() throws Exception {
    UUID customerId = UUID.randomUUID();
    UUID supportId = UUID.randomUUID();
    UUID adminId = UUID.randomUUID();
    UUID unknownId = UUID.randomUUID();
    registerAsSystem(customerId, AccountRole.CUSTOMER);
    registerAsSystem(supportId, AccountRole.SUPPORT);
    registerAsSystem(adminId, AccountRole.ADMIN);

    String customerToken = testAuth.bearer(customerId, "CUSTOMER");
    String supportToken = testAuth.bearer(supportId, "SUPPORT");
    String adminToken = testAuth.bearer(adminId, "ADMIN");

    // CUSTOMER and ADMIN both get 403 because route/service requires SUPPORT only
    mvc.perform(
            post("/api/v1/admin/accounts/{userId}/block", customerId)
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"Self block\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error").isNotEmpty());

    // Filter-chain RBAC must reject unauthorized caller with 403 even on blank payload (not 400)
    mvc.perform(
            post("/api/v1/admin/accounts/{userId}/block", customerId)
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"   \"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mvc.perform(
            post("/api/v1/admin/accounts/{userId}/unblock", customerId)
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"Self unblock\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mvc.perform(
            post("/api/v1/admin/accounts/{userId}/block", customerId)
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"Admin block\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mvc.perform(
            post("/api/v1/admin/accounts/{userId}/block", customerId)
                .header("Authorization", supportToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"Suspicious activity\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.manuallyBlocked").value(true));

    mvc.perform(
            post("/api/v1/admin/accounts/{userId}/unblock", customerId)
                .header("Authorization", supportToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"Identity confirmed\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.manuallyBlocked").value(false));

    Integer blockAudits =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM audit_logs WHERE entity_id = ? AND actor_id = ? AND action = 'ACCOUNT_MANUALLY_BLOCKED' AND reason = ?",
            Integer.class,
            customerId.toString(),
            supportId,
            "Suspicious activity");
    Integer unblockAudits =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM audit_logs WHERE entity_id = ? AND actor_id = ? AND action = 'ACCOUNT_MANUALLY_UNBLOCKED' AND reason = ?",
            Integer.class,
            customerId.toString(),
            supportId,
            "Identity confirmed");
    assertThat(blockAudits).isEqualTo(1);
    assertThat(unblockAudits).isEqualTo(1);

    mvc.perform(
            post("/api/v1/admin/accounts/{userId}/block", unknownId)
                .header("Authorization", supportToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\": \"Missing\"}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }

  private void registerAsSystem(UUID userId, AccountRole role) {
    SecurityContext previous = SecurityContextHolder.getContext();
    SecurityContext context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(
        new UsernamePasswordAuthenticationToken(
            "00000000-0000-0000-0000-000000000001", "test", List.of(() -> "ROLE_ADMIN")));
    SecurityContextHolder.setContext(context);
    try {
      accountsService.registerAccount(userId, role, VerificationLevel.BASIC);
    } finally {
      SecurityContextHolder.setContext(previous);
    }
  }
}
