package tech.eyadsharkawy.ledgerlock.e2e;

import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tech.eyadsharkawy.ledgerlock.accounts.AccountRole;
import tech.eyadsharkawy.ledgerlock.accounts.AccountsService;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;
import tech.eyadsharkawy.ledgerlock.integration.AbstractMockServerTest;
import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentStatus;
import tech.eyadsharkawy.ledgerlock.integration.mock.MockBillerControl.Behavior;
import tech.eyadsharkawy.ledgerlock.payment.UnknownPaymentRetryScheduler;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;
import tech.eyadsharkawy.ledgerlock.testsupport.TestAuth;
import tech.eyadsharkawy.ledgerlock.testsupport.TestcontainersConfiguration;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
    properties = {
      "ledgerlock.billers.timeout=1s",
      "ledgerlock.mock.enabled=true",
      "ledgerlock.billers.electroco.hmac-key=test-electroco-key",
      "ledgerlock.payment.retry-scheduler.enabled=true",
      "ledgerlock.payment.retry-scheduler.poll-interval=60m",
      "ledgerlock.payment.unknown-retry-delays[0]=1ms",
      "ledgerlock.payment.unknown-retry-delays[1]=1ms",
      "ledgerlock.payment.unknown-retry-delays[2]=1ms"
    })
@AutoConfigureMockMvc
class PaymentOrchestrationApiTests extends AbstractMockServerTest {

  private static final int PORT = freePort();
  private static final Path OUTBOX = tempDir();

  @Autowired private MockMvc mvc;
  @Autowired private TestAuth auth;
  @Autowired private AccountsService accountsService;
  @Autowired private UnknownPaymentRetryScheduler retryScheduler;
  @Autowired private ObjectMapper mapper;

  @DynamicPropertySource
  static void registerProps(DynamicPropertyRegistry registry) {
    registerMockServer(registry, PORT, OUTBOX);
  }

  @AfterEach
  void cleanUp() {
    control.reset();
    SecurityContextHolder.clearContext();
  }

  @Test
  void executesSyncInquiryAndPaymentAndSupportsLookupAndIdempotency() throws Exception {
    UUID customerId = UUID.randomUUID();
    authenticate(customerId, "ROLE_CUSTOMER");
    accountsService.registerAccount(customerId, AccountRole.CUSTOMER, VerificationLevel.BASIC);
    accountsService.creditTopUp(
        customerId, new BigDecimal("500.00"), "TOPUP-API-1", "Initial deposit");

    String bearer = auth.bearer(customerId, "CUSTOMER");
    mvc.perform(
            post("/api/v1/payments/inquiries")
                .header("Authorization", bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"billerCode":"ELECTROCO","serviceCode":"ELECTRICITY","fields":{"meterNumber":"12345678"}}
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.billerCode").value("ELECTROCO"))
        .andExpect(jsonPath("$.serviceFee").value(2.50));

    String paymentRef = "LL-API-" + UUID.randomUUID();
    String body =
        """
        {"paymentReference":"%s","payerUserId":"%s","billerCode":"ELECTROCO","serviceCategory":"ELECTRICITY","billAmount":100.00,"customerIdentifier":"12345678"}
        """
            .formatted(paymentRef, customerId);

    mvc.perform(
            post("/api/v1/payments")
                .header("Authorization", bearer)
                .header("Idempotency-Key", "idem-" + paymentRef)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("COMPLETED"))
        .andExpect(jsonPath("$.billerTransactionId").isNotEmpty())
        .andExpect(jsonPath("$.ledgerEntries", hasSize(greaterThanOrEqualTo(2))));

    mvc.perform(
            post("/api/v1/payments")
                .header("Authorization", bearer)
                .header("Idempotency-Key", "idem-" + paymentRef)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.duplicate").value(true));

    UUID supportId = UUID.randomUUID();
    authenticate(supportId, "ROLE_SUPPORT");
    mvc.perform(
            get("/api/v1/payments/" + paymentRef)
                .header("Authorization", auth.bearer(supportId, "SUPPORT")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"));

    assertEquals(
        new BigDecimal("397.50"), accountsService.getWallet(customerId).availableBalance());
  }

  @Test
  void marksTimedOutPaymentUnknownAndResolvesViaRetryScheduler() throws Exception {
    UUID customerId = UUID.randomUUID();
    authenticate(customerId, "ROLE_CUSTOMER");
    accountsService.registerAccount(customerId, AccountRole.CUSTOMER, VerificationLevel.BASIC);
    accountsService.creditTopUp(
        customerId, new BigDecimal("200.00"), "TOPUP-UNK-1", "Initial deposit");

    control.set("ELECTROCO", new Behavior(1500, false, null, false));
    String ref = "LL-UNK-" + UUID.randomUUID();
    String resultJson =
        mvc.perform(
                post("/api/v1/payments")
                    .header("Authorization", auth.bearer(customerId, "CUSTOMER"))
                    .header("Idempotency-Key", "idem-" + ref)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"paymentReference":"%s","payerUserId":"%s","billerCode":"ELECTROCO","serviceCategory":"ELECTRICITY","billAmount":50.00,"customerIdentifier":"12345678"}
                        """
                            .formatted(ref, customerId)))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.status").value("UNKNOWN"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    JsonNode node = mapper.readTree(resultJson);
    assertEquals("UNKNOWN", node.get("status").asString());

    control.reset();
    await()
        .atMost(Duration.ofSeconds(10))
        .until(
            () ->
                integration.queryStatus("ELECTROCO", ref).status()
                    == BillerPaymentStatus.CONFIRMED);
    retryScheduler.retryDueUnknownPayments();

    UUID supportId = UUID.randomUUID();
    authenticate(supportId, "ROLE_SUPPORT");
    mvc.perform(
            get("/api/v1/payments/" + ref)
                .header("Authorization", auth.bearer(supportId, "SUPPORT")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value(PaymentStatus.COMPLETED.name()));
  }

  private static void authenticate(UUID actorId, String role) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                actorId.toString(), "test", List.of(() -> role)));
  }
}
