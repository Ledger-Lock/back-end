package tech.eyadsharkawy.ledgerlock.e2e;

import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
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
import tech.eyadsharkawy.ledgerlock.notifications.NotificationChannel;
import tech.eyadsharkawy.ledgerlock.notifications.NotificationDtos.NotificationView;
import tech.eyadsharkawy.ledgerlock.notifications.NotificationRetryScheduler;
import tech.eyadsharkawy.ledgerlock.notifications.NotificationService;
import tech.eyadsharkawy.ledgerlock.notifications.NotificationStatus;
import tech.eyadsharkawy.ledgerlock.notifications.SimulatedSmsDispatcher;
import tech.eyadsharkawy.ledgerlock.payment.UnknownPaymentRetryScheduler;
import tech.eyadsharkawy.ledgerlock.testsupport.TestAuth;
import tech.eyadsharkawy.ledgerlock.testsupport.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
    properties = {
      "ledgerlock.billers.timeout=1s",
      "ledgerlock.mock.enabled=true",
      "ledgerlock.mock.topup-callback-delay-ms=100",
      "ledgerlock.billers.electroco.hmac-key=test-electroco-key",
      "ledgerlock.payment.retry-scheduler.poll-interval=60m",
      "ledgerlock.payment.unknown-retry-delays[0]=1ms",
      "ledgerlock.payment.unknown-retry-delays[1]=1ms",
      "ledgerlock.payment.unknown-retry-delays[2]=1ms",
      "ledgerlock.notifications.retry-delays[0]=1ms",
      "ledgerlock.notifications.retry-delays[1]=1ms",
      "ledgerlock.notifications.retry-delays[2]=1ms"
    })
@AutoConfigureMockMvc
class EndToEndPaymentFlowTests extends AbstractMockServerTest {

  private static final int PORT = freePort();
  private static final Path OUTBOX = tempDir();

  @Autowired private MockMvc mvc;
  @Autowired private TestAuth auth;
  @Autowired private AccountsService accountsService;
  @Autowired private NotificationService notificationService;
  @Autowired private UnknownPaymentRetryScheduler unknownRetryScheduler;
  @Autowired private NotificationRetryScheduler notificationRetryScheduler;
  @Autowired private SimulatedSmsDispatcher smsDispatcher;

  @DynamicPropertySource
  static void registerProps(DynamicPropertyRegistry registry) {
    registerMockServer(registry, PORT, OUTBOX);
  }

  @AfterEach
  void cleanUp() {
    control.reset();
    smsDispatcher.setSimulateOutage(false);
    SecurityContextHolder.clearContext();
  }

  @Test
  void electroCoAgentPaymentCompletesCreditsCommissionAndNotifiesViaKafka() throws Exception {
    UUID customerId = registerFundedCustomer("500.00");
    UUID agentId = registerAgent();
    authenticate(agentId, "ROLE_AGENT");

    String ref = "LL-E2E-ELC-" + UUID.randomUUID();
    mvc.perform(
            post("/api/v1/payments")
                .header("Idempotency-Key", "idem-" + ref)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"paymentReference":"%s","payerUserId":"%s","billerCode":"ELECTROCO","serviceCategory":"ELECTRICITY","billAmount":100.00,"customerIdentifier":"12345678"}
                    """
                        .formatted(ref, customerId)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("COMPLETED"))
        .andExpect(jsonPath("$.billerTransactionId").isNotEmpty())
        .andExpect(jsonPath("$.agentCommission").value(1.00));

    assertEquals(
        new BigDecimal("397.50"), accountsService.getWallet(customerId).availableBalance());
    assertEquals(new BigDecimal("1.00"), accountsService.getWallet(agentId).availableBalance());
    awaitNotificationsSent(ref);
  }

  @Test
  void aquaCoRefusalReleasesHoldAndPublishesFailureNotification() throws Exception {
    UUID customerId = registerFundedCustomer("400.00");
    control.set("AQUACO", new Behavior(0, true, "OVERPAYMENT", false));
    authenticate(customerId, "ROLE_CUSTOMER");

    String ref = "LL-E2E-AQUA-FAIL-" + UUID.randomUUID();
    mvc.perform(
            post("/api/v1/payments")
                .header("Idempotency-Key", "idem-" + ref)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"paymentReference":"%s","payerUserId":"%s","billerCode":"AQUACO","serviceCategory":"WATER","billAmount":80.00,"customerIdentifier":"12345678"}
                    """
                        .formatted(ref, customerId)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("REFUNDED"));

    assertEquals(
        new BigDecimal("400.00"), accountsService.getWallet(customerId).availableBalance());
    assertEquals(new BigDecimal("0.00"), accountsService.getWallet(customerId).heldBalance());
    awaitNotificationsSent(ref);
  }

  @Test
  void topUpNetPendingSettlesIdempotentlyAcrossDuplicateCallbacks() throws Exception {
    UUID customerId = registerFundedCustomer("300.00");
    control.set("TOPUPNET", new Behavior(0, false, null, true));
    authenticate(customerId, "ROLE_CUSTOMER");

    String ref = "LL-E2E-TOPUP-" + UUID.randomUUID();
    mvc.perform(
            post("/api/v1/payments")
                .header("Idempotency-Key", "idem-" + ref)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"paymentReference":"%s","payerUserId":"%s","billerCode":"TOPUPNET","serviceCategory":"MOBILE_TOPUP","billAmount":100.00,"customerIdentifier":"01012345678"}
                    """
                        .formatted(ref, customerId)))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.status").value("SENT_TO_BILLER"));

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () -> {
              authenticate(customerId, "ROLE_CUSTOMER");
              mvc.perform(get("/api/v1/payments/" + ref))
                  .andExpect(status().isOk())
                  .andExpect(jsonPath("$.status").value("COMPLETED"));
            });

    assertEquals(
        new BigDecimal("198.50"), accountsService.getWallet(customerId).availableBalance());
    awaitNotificationsSent(ref);
  }

  @Test
  void electroCoTimeoutIsolationAndScheduledRequeryResolution() throws Exception {
    UUID customerA = registerFundedCustomer("200.00");
    UUID customerB = registerFundedCustomer("200.00");
    control.set("ELECTROCO", new Behavior(1500, false, null, false));

    String slowRef = "LL-E2E-SLOW-" + UUID.randomUUID();
    String fastRef = "LL-E2E-FAST-" + UUID.randomUUID();

    CompletableFuture<Void> electroCall =
        CompletableFuture.runAsync(
            () -> {
              authenticate(customerA, "ROLE_CUSTOMER");
              try {
                mvc.perform(
                        post("/api/v1/payments")
                            .header("Idempotency-Key", "idem-" + slowRef)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(
                                """
                                {"paymentReference":"%s","payerUserId":"%s","billerCode":"ELECTROCO","serviceCategory":"ELECTRICITY","billAmount":50.00,"customerIdentifier":"12345678"}
                                """
                                    .formatted(slowRef, customerA)))
                    .andExpect(status().isAccepted())
                    .andExpect(jsonPath("$.status").value("UNKNOWN"));
              } catch (Exception ex) {
                throw new IllegalStateException(ex);
              } finally {
                SecurityContextHolder.clearContext();
              }
            });

    authenticate(customerB, "ROLE_CUSTOMER");
    mvc.perform(
            post("/api/v1/payments")
                .header("Idempotency-Key", "idem-" + fastRef)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"paymentReference":"%s","payerUserId":"%s","billerCode":"AQUACO","serviceCategory":"WATER","billAmount":50.00,"customerIdentifier":"12345678"}
                    """
                        .formatted(fastRef, customerB)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("COMPLETED"));

    electroCall.get(10, TimeUnit.SECONDS);

    control.reset();
    await()
        .atMost(Duration.ofSeconds(10))
        .until(
            () ->
                integration.queryStatus("ELECTROCO", slowRef).status()
                    == BillerPaymentStatus.CONFIRMED);
    int retried = unknownRetryScheduler.retryDueUnknownPayments();
    assertTrue(retried >= 1);

    authenticate(customerA, "ROLE_CUSTOMER");
    mvc.perform(
            get("/api/v1/payments/" + slowRef)
                .header("Authorization", auth.bearer(customerA, "CUSTOMER")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"));
  }

  @Test
  void netCoBatchCsvAndNightlyReconciliationFlagDiscrepancies() throws Exception {
    UUID customerId = registerFundedCustomer("500.00");
    authenticate(customerId, "ROLE_CUSTOMER");

    String netCoRef = "LL-E2E-NETCO-" + UUID.randomUUID();
    mvc.perform(
            post("/api/v1/payments")
                .header("Idempotency-Key", "idem-" + netCoRef)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"paymentReference":"%s","payerUserId":"%s","billerCode":"NETCO","serviceCategory":"INTERNET","billAmount":150.00,"customerIdentifier":"12345678"}
                    """
                        .formatted(netCoRef, customerId)))
        .andExpect(status().isAccepted())
        .andExpect(jsonPath("$.status").value("SENT_TO_BILLER"));

    mvc.perform(post("/api/v1/netco/batches")).andExpect(status().isCreated());
    mvc.perform(
            post("/api/v1/netco/results")
                .contentType("text/csv")
                .content("reference,status,errorCode\n" + netCoRef + ",PAID,\n"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.updated").value(1));

    authenticate(customerId, "ROLE_CUSTOMER");
    mvc.perform(get("/api/v1/payments/" + netCoRef))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"));

    UUID supportId = registerSupport();
    authenticate(supportId, "ROLE_SUPPORT");
    String today = LocalDate.now(ZoneId.of("Africa/Cairo")).toString();
    mvc.perform(
            post("/api/v1/reconciliation/reports")
                .header("Authorization", auth.bearer(supportId, "SUPPORT"))
                .param("billerCode", "NETCO")
                .param("settlementDate", today)
                .contentType("text/csv")
                .content(
                    """
                    reference,amount,status,billerTransactionId
                    %s,150.00,SETTLED,NET-1
                    LL-GHOST-ROW,40.00,SETTLED,NET-2
                    """
                        .formatted(netCoRef)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.matchedCount").value(1))
        .andExpect(jsonPath("$.discrepancyCount").value(1))
        .andExpect(jsonPath("$.discrepancies", hasSize(1)))
        .andExpect(jsonPath("$.discrepancies[0].type").value("MISSING_IN_LEDGERLOCK"));
  }

  @Test
  void notificationOutageExhaustsThreeRetriesWithoutRollingBackPayment() throws Exception {
    smsDispatcher.setSimulateOutage(true);
    UUID customerId = registerFundedCustomer("200.00");
    authenticate(customerId, "ROLE_CUSTOMER");

    String ref = "LL-E2E-NOTIF-RETRY-" + UUID.randomUUID();
    mvc.perform(
            post("/api/v1/payments")
                .header("Idempotency-Key", "idem-" + ref)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"paymentReference":"%s","payerUserId":"%s","billerCode":"ELECTROCO","serviceCategory":"ELECTRICITY","billAmount":50.00,"customerIdentifier":"12345678"}
                    """
                        .formatted(ref, customerId)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("COMPLETED"));

    await()
        .atMost(Duration.ofSeconds(15))
        .untilAsserted(
            () -> assertEquals(2, notificationService.findByPaymentReference(ref).size()));

    await()
        .atMost(Duration.ofSeconds(10))
        .pollInterval(Duration.ofMillis(25))
        .untilAsserted(
            () -> {
              notificationRetryScheduler.retryDueNotifications();
              List<NotificationView> views = notificationService.findByPaymentReference(ref);
              NotificationView sms =
                  views.stream()
                      .filter(v -> v.channel() == NotificationChannel.SMS)
                      .findFirst()
                      .orElseThrow();
              assertEquals(NotificationStatus.UNDELIVERED, sms.status());
              assertEquals(3, sms.attemptCount());
            });

    mvc.perform(get("/api/v1/payments/" + ref))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"));
  }

  private void awaitNotificationsSent(String reference) {
    await()
        .atMost(Duration.ofSeconds(15))
        .untilAsserted(
            () -> {
              List<NotificationView> views = notificationService.findByPaymentReference(reference);
              assertEquals(2, views.size());
              assertEquals(
                  2, views.stream().filter(v -> v.status() == NotificationStatus.SENT).count());
            });
  }

  private UUID registerFundedCustomer(String balance) {
    UUID id = UUID.randomUUID();
    authenticate(id, "ROLE_CUSTOMER");
    accountsService.registerAccount(id, AccountRole.CUSTOMER, VerificationLevel.BASIC);
    accountsService.creditTopUp(id, new BigDecimal(balance), "TOPUP-" + id, "Seed balance");
    return id;
  }

  private UUID registerAgent() {
    UUID id = UUID.randomUUID();
    authenticate(id, "ROLE_AGENT");
    accountsService.registerAccount(id, AccountRole.AGENT, VerificationLevel.VERIFIED);
    return id;
  }

  private UUID registerSupport() {
    UUID id = UUID.randomUUID();
    authenticate(id, "ROLE_SUPPORT");
    accountsService.registerAccount(id, AccountRole.SUPPORT, VerificationLevel.VERIFIED);
    return id;
  }

  private static void authenticate(UUID actorId, String role) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                actorId.toString(), "test", List.of(() -> role)));
  }
}
