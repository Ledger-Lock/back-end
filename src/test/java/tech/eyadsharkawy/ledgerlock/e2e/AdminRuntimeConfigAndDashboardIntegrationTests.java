package tech.eyadsharkawy.ledgerlock.e2e;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;
import tech.eyadsharkawy.ledgerlock.testsupport.TestAuth;
import tech.eyadsharkawy.ledgerlock.testsupport.TestcontainersConfiguration;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AdminRuntimeConfigAndDashboardIntegrationTests {

  @Autowired private MockMvc mvc;
  @Autowired private TestAuth auth;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private JdbcTemplate jdbcTemplate;

  @AfterEach
  void resetRuntimeConfigOverrides() {
    jdbcTemplate.update("DELETE FROM fee_rules");
    jdbcTemplate.update("DELETE FROM fraud_limits");
  }

  @Test
  void adminCanManageRuntimeConfigAndViewDailyTotalsWhileNonAdminIsForbidden() throws Exception {
    String customerBearer = auth.bearer(UUID.randomUUID(), "CUSTOMER");
    String adminBearer = auth.bearer(SecurityActorProvider.SYSTEM_ACTOR_ID, "ADMIN");

    mvc.perform(get("/api/v1/admin/config/fees").header("Authorization", customerBearer))
        .andExpect(status().isForbidden());

    mvc.perform(get("/api/v1/admin/dashboard/daily-totals").header("Authorization", customerBearer))
        .andExpect(status().isForbidden());

    mvc.perform(
            put("/api/v1/admin/config/fees")
                .header("Authorization", adminBearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "fixedFee": 3.00,
                      "agentCommissionRate": 0.40,
                      "mobilePercentageRate": 0.015,
                      "mobileMinimumFee": 1.00,
                      "internetTierThreshold": 100.00,
                      "internetLowTierFee": 2.00,
                      "internetHighTierFee": 4.00,
                      "reason": "Integration test fee update"
                    }
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.fixedFee").value(3.00));

    mvc.perform(
            put("/api/v1/admin/config/fraud-limits")
                .header("Authorization", adminBearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "singlePaymentMinimum": 5.00,
                      "singlePaymentMaximum": 10000.00,
                      "basicDailyLimit": 5500.00,
                      "verifiedDailyLimit": 30000.00,
                      "maxAttempts": 5,
                      "velocityWindowSeconds": 60,
                      "velocityBlockDurationSeconds": 600,
                      "reason": "Integration test limit update"
                    }
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.basicDailyLimit").value(5500.00));

    MvcResult createdPromo =
        mvc.perform(
                post("/api/v1/admin/config/promotions")
                    .header("Authorization", adminBearer)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "billerCode": "AQUACO",
                          "startsAt": "2026-12-18T00:00:00Z",
                          "endsAt": "2026-12-19T00:00:00Z",
                          "reason": "Integration test promo"
                        }
                        """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.billerCode").value("AQUACO"))
            .andReturn();

    JsonNode promoJson = objectMapper.readTree(createdPromo.getResponse().getContentAsString());
    String promoId = promoJson.get("id").asText();

    mvc.perform(
            delete("/api/v1/admin/config/promotions/{id}", promoId)
                .header("Authorization", adminBearer)
                .param("reason", "Cleanup integration test promo"))
        .andExpect(status().isNoContent());

    mvc.perform(
            get("/api/v1/admin/dashboard/daily-totals")
                .header("Authorization", adminBearer)
                .param("date", "2026-12-18"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.date").value("2026-12-18"))
        .andExpect(jsonPath("$.billers").isArray());
  }
}
