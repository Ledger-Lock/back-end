package tech.eyadsharkawy.ledgerlock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tech.eyadsharkawy.ledgerlock.accounts.AccountProfile;
import tech.eyadsharkawy.ledgerlock.accounts.AccountsService;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(
    properties = {
      "ledgerlock.bootstrap-admin.full-name=Bootstrap Admin",
      "ledgerlock.bootstrap-admin.email=bootstrap-admin@ledgerlock.dev",
      "ledgerlock.bootstrap-admin.phone-number=+201099000001",
      "ledgerlock.bootstrap-admin.password=BootstrapPass!2026"
    })
class BootstrapAdminIntegrationTest {

  @Autowired private MockMvc mvc;
  @Autowired private AccountsService accountsService;
  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void bootstrapsDefaultAdminOnStartupAndSkipsSubsequentBootstrap() throws Exception {
    String adminId =
        jdbcTemplate.queryForObject(
            "SELECT id::text FROM users WHERE email = ?",
            String.class,
            "bootstrap-admin@ledgerlock.dev");
    assertThat(adminId).isNotBlank();
    assertThat(adminId).isNotEqualTo(SecurityActorProvider.SYSTEM_ACTOR_ID.toString());

    String role =
        jdbcTemplate.queryForObject(
            "SELECT role FROM users WHERE id = ?::uuid", String.class, adminId);
    String verificationLevel =
        jdbcTemplate.queryForObject(
            "SELECT verification_level FROM users WHERE id = ?::uuid", String.class, adminId);
    assertThat(role).isEqualTo("ADMIN");
    assertThat(verificationLevel).isEqualTo("VERIFIED");

    BigDecimal walletBalance =
        jdbcTemplate.queryForObject(
            "SELECT available_balance FROM wallets WHERE user_id = ?::uuid",
            BigDecimal.class,
            adminId);
    assertThat(walletBalance).isEqualByComparingTo("0.00");

    Integer auditCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM audit_logs WHERE entity_id = ? AND actor_id = ? AND action ="
                + " 'ADMIN_BOOTSTRAPPED'",
            Integer.class,
            adminId,
            SecurityActorProvider.SYSTEM_ACTOR_ID);
    assertThat(auditCount).isEqualTo(1);

    // Bootstrapped ADMIN can authenticate via /api/v1/auth/login
    mvc.perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "email": "bootstrap-admin@ledgerlock.dev",
                      "password": "BootstrapPass!2026"
                    }
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.accessToken").isNotEmpty())
        .andExpect(jsonPath("$.tokenType").value("Bearer"));

    // Calling bootstrapAdmin again when a credentialed ADMIN exists returns empty
    Optional<AccountProfile> secondAttempt =
        accountsService.bootstrapAdmin(
            "Another Admin", "another-admin@ledgerlock.dev", "+201099000002", "AnotherPass!2026");
    assertThat(secondAttempt).isEmpty();
  }
}
