package tech.eyadsharkawy.ledgerlock.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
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
class WalletControllerTest {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  @Autowired private MockMvc mvc;
  @Autowired private AccountsService accountsService;
  @Autowired private TestAuth testAuth;

  @Test
  void ownerCanReadOwnWalletAndBalancesMatchLedgerSumAfterTopUpHoldCaptureAndRelease()
      throws Exception {
    UUID customerId = UUID.randomUUID();
    registerAsSystem(customerId, AccountRole.CUSTOMER);

    runAsActor(
        customerId,
        "CUSTOMER",
        () -> {
          accountsService.creditTopUp(
              customerId, new BigDecimal("500.00"), "TOPUP-" + customerId, "Initial top up");
          accountsService.placeHold(
              customerId, new BigDecimal("120.00"), "PAY-CAP-" + customerId, "Hold for bill 1");
          accountsService.captureHold(
              customerId, new BigDecimal("120.00"), "PAY-CAP-" + customerId, "Capture bill 1");
          accountsService.placeHold(
              customerId, new BigDecimal("80.00"), "PAY-REL-" + customerId, "Hold for bill 2");
          accountsService.releaseHold(
              customerId, new BigDecimal("80.00"), "PAY-REL-" + customerId, "Release bill 2");
          accountsService.recordFeeRevenue(
              new BigDecimal("2.50"), "FEE-" + customerId, "Platform fee");
        });

    String token = testAuth.bearer(customerId, "CUSTOMER");

    MvcResult walletResult =
        mvc.perform(get("/api/v1/wallets/me").header("Authorization", token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.walletId").isNotEmpty())
            .andExpect(jsonPath("$.currency").value("EGP"))
            .andExpect(jsonPath("$.availableBalance").value(380.00))
            .andExpect(jsonPath("$.heldBalance").value(0.00))
            .andReturn();

    JsonNode walletJson = MAPPER.readTree(walletResult.getResponse().getContentAsString());

    MvcResult txResult =
        mvc.perform(get("/api/v1/wallets/me/transactions").header("Authorization", token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.page").value(0))
            .andExpect(jsonPath("$.size").value(20))
            .andExpect(jsonPath("$.totalElements").value(5))
            .andExpect(jsonPath("$.totalPages").value(1))
            .andExpect(jsonPath("$.items[0].type").value("TOP_UP"))
            .andExpect(jsonPath("$.items[0].availableAfter").value(500.00))
            .andExpect(jsonPath("$.items[0].heldAfter").value(0.00))
            .andExpect(jsonPath("$.items[1].type").value("HOLD"))
            .andExpect(jsonPath("$.items[2].type").value("CAPTURE"))
            .andExpect(jsonPath("$.items[3].type").value("HOLD"))
            .andExpect(jsonPath("$.items[4].type").value("RELEASE"))
            .andExpect(jsonPath("$.items[4].availableAfter").value(380.00))
            .andExpect(jsonPath("$.items[4].heldAfter").value(0.00))
            .andReturn();

    JsonNode txJson = MAPPER.readTree(txResult.getResponse().getContentAsString());
    BigDecimal derivedAvailable = BigDecimal.ZERO;
    BigDecimal derivedHeld = BigDecimal.ZERO;
    for (JsonNode item : txJson.get("items")) {
      String type = item.get("type").asText();
      BigDecimal amount = item.get("amount").decimalValue();
      assertThat(item.get("paymentReference").asText()).doesNotStartWith("FEE-");
      switch (type) {
        case "TOP_UP", "REFUND", "AGENT_COMMISSION" ->
            derivedAvailable = derivedAvailable.add(amount);
        case "HOLD" -> {
          derivedAvailable = derivedAvailable.subtract(amount);
          derivedHeld = derivedHeld.add(amount);
        }
        case "RELEASE" -> {
          derivedHeld = derivedHeld.subtract(amount);
          derivedAvailable = derivedAvailable.add(amount);
        }
        case "CAPTURE" -> derivedHeld = derivedHeld.subtract(amount);
        case "COMMISSION_REVERSAL" -> derivedAvailable = derivedAvailable.subtract(amount);
        default -> throw new IllegalStateException("Unexpected type: " + type);
      }
    }

    assertThat(derivedAvailable)
        .isEqualByComparingTo(walletJson.get("availableBalance").decimalValue());
    assertThat(derivedHeld).isEqualByComparingTo(walletJson.get("heldBalance").decimalValue());
  }

  @Test
  void otherCustomerGetsForbiddenForAnotherUsersWalletAndTransactions() throws Exception {
    UUID ownerId = UUID.randomUUID();
    UUID otherCustomerId = UUID.randomUUID();
    registerAsSystem(ownerId, AccountRole.CUSTOMER);
    registerAsSystem(otherCustomerId, AccountRole.CUSTOMER);

    String otherToken = testAuth.bearer(otherCustomerId, "CUSTOMER");

    mvc.perform(get("/api/v1/wallets/{userId}", ownerId).header("Authorization", otherToken))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mvc.perform(
            get("/api/v1/wallets/{userId}/transactions", ownerId)
                .header("Authorization", otherToken))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }

  @Test
  void supportCanReadAnyCustomersWalletAndTransactionsAndUnknownUserReturns404() throws Exception {
    UUID customerId = UUID.randomUUID();
    UUID supportId = UUID.randomUUID();
    UUID unknownUserId = UUID.randomUUID();
    registerAsSystem(customerId, AccountRole.CUSTOMER);
    registerAsSystem(supportId, AccountRole.SUPPORT);

    runAsActor(
        customerId,
        "CUSTOMER",
        () ->
            accountsService.creditTopUp(
                customerId, new BigDecimal("100.00"), "SUP-TOPUP-" + customerId, "Top up"));

    String supportToken = testAuth.bearer(supportId, "SUPPORT");

    mvc.perform(get("/api/v1/wallets/{userId}", customerId).header("Authorization", supportToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.currency").value("EGP"))
        .andExpect(jsonPath("$.availableBalance").value(100.00))
        .andExpect(jsonPath("$.heldBalance").value(0.00));

    mvc.perform(
            get("/api/v1/wallets/{userId}/transactions", customerId)
                .header("Authorization", supportToken))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.items[0].type").value("TOP_UP"));

    mvc.perform(
            get("/api/v1/wallets/{userId}", unknownUserId).header("Authorization", supportToken))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mvc.perform(
            get("/api/v1/wallets/{userId}/transactions", unknownUserId)
                .header("Authorization", supportToken))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").isNotEmpty());
  }

  @Test
  void paginationBoundariesTypeFilterAndStableOrderingAreEnforced() throws Exception {
    UUID customerId = UUID.randomUUID();
    registerAsSystem(customerId, AccountRole.CUSTOMER);

    runAsActor(
        customerId,
        "CUSTOMER",
        () -> {
          accountsService.creditTopUp(
              customerId, new BigDecimal("50.00"), "P-TOP-1-" + customerId, "Topup 1");
          accountsService.creditTopUp(
              customerId, new BigDecimal("60.00"), "P-TOP-2-" + customerId, "Topup 2");
          accountsService.placeHold(
              customerId, new BigDecimal("10.00"), "P-HOLD-1-" + customerId, "Hold 1");
          accountsService.creditTopUp(
              customerId, new BigDecimal("70.00"), "P-TOP-3-" + customerId, "Topup 3");
        });

    String token = testAuth.bearer(customerId, "CUSTOMER");

    MvcResult page0 =
        mvc.perform(
                get("/api/v1/wallets/me/transactions")
                    .param("page", "0")
                    .param("size", "2")
                    .header("Authorization", token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.page").value(0))
            .andExpect(jsonPath("$.size").value(2))
            .andExpect(jsonPath("$.totalElements").value(4))
            .andExpect(jsonPath("$.totalPages").value(2))
            .andExpect(jsonPath("$.items.length()").value(2))
            .andReturn();

    MvcResult page1 =
        mvc.perform(
                get("/api/v1/wallets/me/transactions")
                    .param("page", "1")
                    .param("size", "2")
                    .header("Authorization", token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items.length()").value(2))
            .andReturn();

    List<String> ascIds = new ArrayList<>();
    for (JsonNode item : MAPPER.readTree(page0.getResponse().getContentAsString()).get("items")) {
      ascIds.add(item.get("id").asText());
    }
    for (JsonNode item : MAPPER.readTree(page1.getResponse().getContentAsString()).get("items")) {
      ascIds.add(item.get("id").asText());
    }
    assertThat(ascIds).doesNotHaveDuplicates().hasSize(4);

    MvcResult descResult =
        mvc.perform(
                get("/api/v1/wallets/me/transactions")
                    .param("sort", "desc")
                    .header("Authorization", token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items.length()").value(4))
            .andReturn();

    List<String> descIds = new ArrayList<>();
    for (JsonNode item :
        MAPPER.readTree(descResult.getResponse().getContentAsString()).get("items")) {
      descIds.add(item.get("id").asText());
    }
    assertThat(descIds).containsExactly(ascIds.get(3), ascIds.get(2), ascIds.get(1), ascIds.get(0));

    mvc.perform(
            get("/api/v1/wallets/me/transactions")
                .param("type", "HOLD")
                .header("Authorization", token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.totalElements").value(1))
        .andExpect(jsonPath("$.items[0].type").value("HOLD"));

    mvc.perform(
            get("/api/v1/wallets/me/transactions")
                .param("page", "-1")
                .header("Authorization", token))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mvc.perform(
            get("/api/v1/wallets/me/transactions")
                .param("size", "0")
                .header("Authorization", token))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mvc.perform(
            get("/api/v1/wallets/me/transactions")
                .param("size", "101")
                .header("Authorization", token))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());

    mvc.perform(
            get("/api/v1/wallets/me/transactions")
                .param("sort", "invalid")
                .header("Authorization", token))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").isNotEmpty());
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
