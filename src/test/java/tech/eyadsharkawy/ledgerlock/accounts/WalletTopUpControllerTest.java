package tech.eyadsharkawy.ledgerlock.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;
import tech.eyadsharkawy.ledgerlock.testsupport.TestAuth;
import tech.eyadsharkawy.ledgerlock.testsupport.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class WalletTopUpControllerTest {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  @Autowired private MockMvc mvc;
  @Autowired private AccountsService accountsService;
  @Autowired private TestAuth testAuth;
  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void customerCardTopUpSucceedsAndWritesAuditAndLedger() throws Exception {
    UUID customerId = UUID.randomUUID();
    registerAsSystem(customerId, AccountRole.CUSTOMER);
    String token = testAuth.bearer(customerId, "CUSTOMER");
    String key = "card-topup-" + UUID.randomUUID();

    MvcResult result =
        mvc.perform(
                post("/api/v1/wallets/top-ups")
                    .header("Authorization", token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "amount": 250.00,
                          "method": "CARD_SIMULATED",
                          "idempotencyKey": "%s"
                        }
                        """
                            .formatted(key)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.type").value("TOP_UP"))
            .andExpect(jsonPath("$.amount").value(250.00))
            .andExpect(jsonPath("$.availableAfter").value(250.00))
            .andExpect(jsonPath("$.heldAfter").value(0.00))
            .andReturn();

    String paymentReference =
        MAPPER.readTree(result.getResponse().getContentAsString()).get("paymentReference").asText();
    assertThat(paymentReference).hasSizeLessThanOrEqualTo(64);

    mvc.perform(get("/api/v1/wallets/me").header("Authorization", token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.availableBalance").value(250.00));

    Integer auditCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM audit_logs WHERE entity_id = ? AND actor_id = ? AND action = 'WALLET_TOP_UP' AND reason LIKE '%CARD_SIMULATED%'",
            Integer.class, paymentReference, customerId);
    assertThat(auditCount).isEqualTo(1);
  }

  @Test
  void agentCashTopUpSucceedsAndAuditsAgentAsActor() throws Exception {
    UUID agentId = UUID.randomUUID();
    UUID customerId = UUID.randomUUID();
    registerAsSystem(agentId, AccountRole.AGENT);
    registerAsSystem(customerId, AccountRole.CUSTOMER);
    String agentToken = testAuth.bearer(agentId, "AGENT");
    String customerToken = testAuth.bearer(customerId, "CUSTOMER");
    String key = "agent-topup-" + UUID.randomUUID();

    MvcResult result =
        mvc.perform(
                post("/api/v1/wallets/top-ups")
                    .header("Authorization", agentToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "amount": 150.50,
                          "method": "AGENT_CASH",
                          "idempotencyKey": "%s",
                          "targetUserId": "%s"
                        }
                        """
                            .formatted(key, customerId)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.type").value("TOP_UP"))
            .andExpect(jsonPath("$.amount").value(150.50))
            .andExpect(jsonPath("$.availableAfter").value(150.50))
            .andReturn();

    String paymentReference =
        MAPPER.readTree(result.getResponse().getContentAsString()).get("paymentReference").asText();

    mvc.perform(get("/api/v1/wallets/me").header("Authorization", customerToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.availableBalance").value(150.50));

    Integer auditCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM audit_logs WHERE entity_id = ? AND actor_id = ? AND action = 'WALLET_TOP_UP' AND reason LIKE '%AGENT_CASH%'",
            Integer.class, paymentReference, agentId);
    assertThat(auditCount).isEqualTo(1);
  }

  @Test
  void agentTryingCardMethodIsForbidden() throws Exception {
    UUID agentId = UUID.randomUUID();
    UUID customerId = UUID.randomUUID();
    registerAsSystem(agentId, AccountRole.AGENT);
    registerAsSystem(customerId, AccountRole.CUSTOMER);
    String agentToken = testAuth.bearer(agentId, "AGENT");

    mvc.perform(
            post("/api/v1/wallets/top-ups")
                .header("Authorization", agentToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "amount": 100.00,
                      "method": "CARD_SIMULATED",
                      "idempotencyKey": "%s",
                      "targetUserId": "%s"
                    }
                    """
                        .formatted("agent-card-" + UUID.randomUUID(), customerId)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }

  @Test
  void customerToppingUpSomeoneElseReturns403() throws Exception {
    UUID customerId = UUID.randomUUID();
    UUID otherCustomerId = UUID.randomUUID();
    registerAsSystem(customerId, AccountRole.CUSTOMER);
    registerAsSystem(otherCustomerId, AccountRole.CUSTOMER);
    String token = testAuth.bearer(customerId, "CUSTOMER");

    mvc.perform(
            post("/api/v1/wallets/top-ups")
                .header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "amount": 100.00,
                      "method": "CARD_SIMULATED",
                      "idempotencyKey": "%s",
                      "targetUserId": "%s"
                    }
                    """
                        .formatted("other-cust-" + UUID.randomUUID(), otherCustomerId)))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }

  @Test
  void inactiveTargetReturns409() throws Exception {
    UUID agentId = UUID.randomUUID();
    UUID inactiveCustomerId = UUID.randomUUID();
    registerAsSystem(agentId, AccountRole.AGENT);
    registerAsSystem(inactiveCustomerId, AccountRole.CUSTOMER);
    runAsActor(
        UUID.fromString("00000000-0000-0000-0000-000000000001"),
        "ADMIN",
        () -> accountsService.deactivateAccount(inactiveCustomerId, "Deactivated for test"));

    String agentToken = testAuth.bearer(agentId, "AGENT");

    mvc.perform(
            post("/api/v1/wallets/top-ups")
                .header("Authorization", agentToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "amount": 100.00,
                      "method": "AGENT_CASH",
                      "idempotencyKey": "%s",
                      "targetUserId": "%s"
                    }
                    """
                        .formatted("inactive-" + UUID.randomUUID(), inactiveCustomerId)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }

  @Test
  void replayReturnsOriginalEntryAndConflictingReplayReturns409() throws Exception {
    UUID customer1 = UUID.randomUUID();
    registerAsSystem(customer1, AccountRole.CUSTOMER);

    String customer1Token = testAuth.bearer(customer1, "CUSTOMER");
    String key = "replay-key-" + UUID.randomUUID();

    MvcResult first =
        mvc.perform(
                post("/api/v1/wallets/top-ups")
                    .header("Authorization", customer1Token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "amount": 200.00,
                          "method": "CARD_SIMULATED",
                          "idempotencyKey": "%s"
                        }
                        """
                            .formatted(key)))
            .andExpect(status().isOk())
            .andReturn();

    MvcResult replay =
        mvc.perform(
                post("/api/v1/wallets/top-ups")
                    .header("Authorization", customer1Token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "amount": 200.00,
                          "method": "CARD_SIMULATED",
                          "idempotencyKey": "%s"
                        }
                        """
                            .formatted(key)))
            .andExpect(status().isOk())
            .andReturn();

    JsonNode firstJson = MAPPER.readTree(first.getResponse().getContentAsString());
    JsonNode replayJson = MAPPER.readTree(replay.getResponse().getContentAsString());
    assertThat(replayJson.get("id").asText()).isEqualTo(firstJson.get("id").asText());

    Integer ledgerCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM ledger_entries WHERE wallet_id = (SELECT id FROM wallets WHERE user_id = ?)",
            Integer.class,
            customer1);
    assertThat(ledgerCount).isEqualTo(1);

    // Different amount -> 409
    mvc.perform(
            post("/api/v1/wallets/top-ups")
                .header("Authorization", customer1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "amount": 201.00,
                      "method": "CARD_SIMULATED",
                      "idempotencyKey": "%s"
                    }
                    """
                        .formatted(key)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }

  @Test
  void customerTryingAgentCashMethodIsForbidden() throws Exception {
    UUID customerId = UUID.randomUUID();
    registerAsSystem(customerId, AccountRole.CUSTOMER);
    String token = testAuth.bearer(customerId, "CUSTOMER");

    mvc.perform(
            post("/api/v1/wallets/top-ups")
                .header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "amount": 200.00,
                      "method": "AGENT_CASH",
                      "idempotencyKey": "%s"
                    }
                    """
                        .formatted("cust-agent-cash-" + UUID.randomUUID())))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }

  @Test
  void twentyConcurrentIdenticalTopUpsProduceExactlyOneLedgerEntryAndConsistentBalance()
      throws Exception {
    UUID customerId = UUID.randomUUID();
    registerAsSystem(customerId, AccountRole.CUSTOMER);
    String token = testAuth.bearer(customerId, "CUSTOMER");
    String key = "concurrent-" + UUID.randomUUID();
    String body =
        """
        {
          "amount": 300.00,
          "method": "CARD_SIMULATED",
          "idempotencyKey": "%s"
        }
        """
            .formatted(key);

    int threads = 20;
    CountDownLatch ready = new CountDownLatch(threads);
    CountDownLatch start = new CountDownLatch(1);
    ExecutorService executor = Executors.newFixedThreadPool(threads);
    try {
      List<Callable<Integer>> tasks = new ArrayList<>();
      for (int i = 0; i < threads; i++) {
        tasks.add(
            () -> {
              ready.countDown();
              start.await();
              MvcResult result =
                  mvc.perform(
                          post("/api/v1/wallets/top-ups")
                              .header("Authorization", token)
                              .contentType(MediaType.APPLICATION_JSON)
                              .content(body))
                      .andReturn();
              return result.getResponse().getStatus();
            });
      }
      List<Future<Integer>> futures = new ArrayList<>();
      for (Callable<Integer> task : tasks) {
        futures.add(executor.submit(task));
      }
      ready.await();
      start.countDown();

      for (Future<Integer> future : futures) {
        assertThat(future.get()).isEqualTo(200);
      }
    } finally {
      executor.shutdownNow();
    }

    Integer ledgerCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM ledger_entries WHERE wallet_id = (SELECT id FROM wallets WHERE user_id = ?)",
            Integer.class,
            customerId);
    assertThat(ledgerCount).isEqualTo(1);

    BigDecimal ledgerSum =
        jdbcTemplate.queryForObject(
            "SELECT COALESCE(SUM(amount), 0) FROM ledger_entries WHERE wallet_id = (SELECT id FROM wallets WHERE user_id = ?)",
            BigDecimal.class,
            customerId);
    BigDecimal walletAvailable =
        jdbcTemplate.queryForObject(
            "SELECT available_balance FROM wallets WHERE user_id = ?",
            BigDecimal.class,
            customerId);
    assertThat(walletAvailable).isEqualByComparingTo("300.00").isEqualByComparingTo(ledgerSum);
  }

  @Test
  void amountPrecisionAndConfiguredLimitsAreValidated() throws Exception {
    UUID customerId = UUID.randomUUID();
    registerAsSystem(customerId, AccountRole.CUSTOMER);
    String token = testAuth.bearer(customerId, "CUSTOMER");

    // More than 2 decimal places -> 400
    mvc.perform(
            post("/api/v1/wallets/top-ups")
                .header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "amount": 50.123,
                      "method": "CARD_SIMULATED",
                      "idempotencyKey": "%s"
                    }
                    """
                        .formatted("prec-" + UUID.randomUUID())))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());

    // Below minimum -> 400
    mvc.perform(
            post("/api/v1/wallets/top-ups")
                .header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "amount": 5.00,
                      "method": "CARD_SIMULATED",
                      "idempotencyKey": "%s"
                    }
                    """
                        .formatted("min-" + UUID.randomUUID())))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());

    // Above maximum -> 400
    mvc.perform(
            post("/api/v1/wallets/top-ups")
                .header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "amount": 50000.01,
                      "method": "CARD_SIMULATED",
                      "idempotencyKey": "%s"
                    }
                    """
                        .formatted("max-" + UUID.randomUUID())))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }

  @Test
  void twoCustomersUsingSameIdempotencyKeyWithDifferentAmountsBothSucceed() throws Exception {
    UUID customer1 = UUID.randomUUID();
    UUID customer2 = UUID.randomUUID();
    registerAsSystem(customer1, AccountRole.CUSTOMER);
    registerAsSystem(customer2, AccountRole.CUSTOMER);
    String token1 = testAuth.bearer(customer1, "CUSTOMER");
    String token2 = testAuth.bearer(customer2, "CUSTOMER");
    String sharedKey = "shared-key-" + UUID.randomUUID();

    MvcResult res1 =
        mvc.perform(
                post("/api/v1/wallets/top-ups")
                    .header("Authorization", token1)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "amount": 100.00,
                          "method": "CARD_SIMULATED",
                          "idempotencyKey": "%s"
                        }
                        """
                            .formatted(sharedKey)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.amount").value(100.00))
            .andReturn();

    MvcResult res2 =
        mvc.perform(
                post("/api/v1/wallets/top-ups")
                    .header("Authorization", token2)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "amount": 250.00,
                          "method": "CARD_SIMULATED",
                          "idempotencyKey": "%s"
                        }
                        """
                            .formatted(sharedKey)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.amount").value(250.00))
            .andReturn();

    JsonNode json1 = MAPPER.readTree(res1.getResponse().getContentAsString());
    JsonNode json2 = MAPPER.readTree(res2.getResponse().getContentAsString());
    assertThat(json1.get("id").asText()).isNotEqualTo(json2.get("id").asText());
    assertThat(json1.get("paymentReference").asText())
        .isNotEqualTo(json2.get("paymentReference").asText());
  }

  @Test
  void agentReusingIdempotencyKeyForDifferentCustomerReturns409() throws Exception {
    UUID agentId = UUID.randomUUID();
    UUID customer1 = UUID.randomUUID();
    UUID customer2 = UUID.randomUUID();
    registerAsSystem(agentId, AccountRole.AGENT);
    registerAsSystem(customer1, AccountRole.CUSTOMER);
    registerAsSystem(customer2, AccountRole.CUSTOMER);
    String agentToken = testAuth.bearer(agentId, "AGENT");
    String key = "agent-reuse-" + UUID.randomUUID();

    mvc.perform(
            post("/api/v1/wallets/top-ups")
                .header("Authorization", agentToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "amount": 120.00,
                      "method": "AGENT_CASH",
                      "idempotencyKey": "%s",
                      "targetUserId": "%s"
                    }
                    """
                        .formatted(key, customer1)))
        .andExpect(status().isOk());

    mvc.perform(
            post("/api/v1/wallets/top-ups")
                .header("Authorization", agentToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {
                      "amount": 120.00,
                      "method": "AGENT_CASH",
                      "idempotencyKey": "%s",
                      "targetUserId": "%s"
                    }
                    """
                        .formatted(key, customer2)))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }

  @Test
  void replayBySameActorReturnsOriginalEntryWithNoExtraLedgerOrAuditRow() throws Exception {
    UUID customerId = UUID.randomUUID();
    registerAsSystem(customerId, AccountRole.CUSTOMER);
    String token = testAuth.bearer(customerId, "CUSTOMER");
    String key = "exact-replay-" + UUID.randomUUID();

    MvcResult first =
        mvc.perform(
                post("/api/v1/wallets/top-ups")
                    .header("Authorization", token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "amount": 175.00,
                          "method": "CARD_SIMULATED",
                          "idempotencyKey": "%s"
                        }
                        """
                            .formatted(key)))
            .andExpect(status().isOk())
            .andReturn();

    MvcResult replay =
        mvc.perform(
                post("/api/v1/wallets/top-ups")
                    .header("Authorization", token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {
                          "amount": 175.00,
                          "method": "CARD_SIMULATED",
                          "idempotencyKey": "%s"
                        }
                        """
                            .formatted(key)))
            .andExpect(status().isOk())
            .andReturn();

    JsonNode firstJson = MAPPER.readTree(first.getResponse().getContentAsString());
    JsonNode replayJson = MAPPER.readTree(replay.getResponse().getContentAsString());
    assertThat(replayJson.get("id").asText()).isEqualTo(firstJson.get("id").asText());

    String paymentReference = firstJson.get("paymentReference").asText();
    Integer ledgerCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM ledger_entries WHERE payment_reference = ?",
            Integer.class,
            paymentReference);
    Integer auditCount =
        jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM audit_logs WHERE entity_id = ? AND action = 'WALLET_TOP_UP'",
            Integer.class,
            paymentReference);
    assertThat(ledgerCount).isEqualTo(1);
    assertThat(auditCount).isEqualTo(1);
  }

  @Test
  void concurrentAgentTopUpWithSameKeyForTwoCustomersCreditsOnlyOne() throws Exception {
    UUID agentId = UUID.randomUUID();
    UUID customer1 = UUID.randomUUID();
    UUID customer2 = UUID.randomUUID();
    registerAsSystem(agentId, AccountRole.AGENT);
    registerAsSystem(customer1, AccountRole.CUSTOMER);
    registerAsSystem(customer2, AccountRole.CUSTOMER);

    String agentToken = testAuth.bearer(agentId, "AGENT");
    String key = "concurrent-agent-cross-" + UUID.randomUUID();
    List<UUID> targets = List.of(customer1, customer2);

    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch start = new CountDownLatch(1);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      List<Future<Integer>> futures = new ArrayList<>();
      for (UUID target : targets) {
        Callable<Integer> task =
            () -> {
              ready.countDown();
              start.await();
              return mvc.perform(
                      post("/api/v1/wallets/top-ups")
                          .header("Authorization", agentToken)
                          .contentType(MediaType.APPLICATION_JSON)
                          .content(
                              """
                              {
                                "amount": 120.00,
                                "method": "AGENT_CASH",
                                "idempotencyKey": "%s",
                                "targetUserId": "%s"
                              }
                              """
                                  .formatted(key, target)))
                  .andReturn()
                  .getResponse()
                  .getStatus();
            };
        futures.add(pool.submit(task));
      }
      ready.await();
      start.countDown();

      List<Integer> statuses = new ArrayList<>();
      for (Future<Integer> future : futures) {
        statuses.add(future.get());
      }
      assertThat(statuses).containsExactlyInAnyOrder(200, 409);
    } finally {
      pool.shutdownNow();
    }

    Integer totalEntries =
        jdbcTemplate.queryForObject(
            """
            SELECT COUNT(*) FROM ledger_entries
            WHERE entry_type = 'TOP_UP'
              AND wallet_id IN (SELECT id FROM wallets WHERE user_id IN (?, ?))
            """,
            Integer.class,
            customer1,
            customer2);
    assertThat(totalEntries).isEqualTo(1);
  }

  private void registerAsSystem(UUID userId, AccountRole role) {
    runAsActor(
        UUID.fromString("00000000-0000-0000-0000-000000000001"),
        "ADMIN",
        () -> accountsService.registerAccount(userId, role, VerificationLevel.BASIC));
  }

  private void runAsActor(UUID actorId, String role, Runnable action) {
    SecurityContext previous = SecurityContextHolder.getContext();
    SecurityContext context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(
        new UsernamePasswordAuthenticationToken(
            actorId.toString(), "test", List.of(() -> "ROLE_" + role)));
    SecurityContextHolder.setContext(context);
    try {
      action.run();
    } finally {
      SecurityContextHolder.setContext(previous);
    }
  }
}
