package tech.eyadsharkawy.ledgerlock.e2e;

import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import tech.eyadsharkawy.ledgerlock.accounts.AccountRole;
import tech.eyadsharkawy.ledgerlock.accounts.AccountsService;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;
import tech.eyadsharkawy.ledgerlock.fees.ServiceCategory;
import tech.eyadsharkawy.ledgerlock.notifications.NotificationChannel;
import tech.eyadsharkawy.ledgerlock.notifications.NotificationDtos.NotificationView;
import tech.eyadsharkawy.ledgerlock.notifications.NotificationRetryScheduler;
import tech.eyadsharkawy.ledgerlock.notifications.NotificationService;
import tech.eyadsharkawy.ledgerlock.notifications.NotificationStatus;
import tech.eyadsharkawy.ledgerlock.notifications.SimulatedSmsDispatcher;
import tech.eyadsharkawy.ledgerlock.payment.PaymentExecutionResult;
import tech.eyadsharkawy.ledgerlock.payment.PaymentExecutionService;
import tech.eyadsharkawy.ledgerlock.payment.PaymentRequest;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;
import tech.eyadsharkawy.ledgerlock.testsupport.TestAuth;
import tech.eyadsharkawy.ledgerlock.testsupport.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(
    properties = {
      "ledgerlock.notifications.retry-delays[0]=1ms",
      "ledgerlock.notifications.retry-delays[1]=1ms",
      "ledgerlock.notifications.retry-delays[2]=1ms"
    })
@AutoConfigureMockMvc
class NotificationKafkaIntegrationTests {

  @Autowired private MockMvc mvc;
  @Autowired private TestAuth auth;
  @Autowired private AccountsService accountsService;
  @Autowired private PaymentExecutionService paymentExecutionService;
  @Autowired private NotificationService notificationService;
  @Autowired private NotificationRetryScheduler retryScheduler;
  @Autowired private SimulatedSmsDispatcher smsDispatcher;

  @AfterEach
  void cleanUp() {
    smsDispatcher.setSimulateOutage(false);
    SecurityContextHolder.clearContext();
  }

  @Test
  void dispatchesSmsAndPushNotificationsViaKafkaWhenPaymentCompletes() throws Exception {
    UUID customerId = UUID.randomUUID();
    authenticate(customerId, "ROLE_CUSTOMER");
    accountsService.registerAccount(customerId, AccountRole.CUSTOMER, VerificationLevel.BASIC);
    accountsService.creditTopUp(customerId, new BigDecimal("200.00"), "TOPUP-KAFKA-1", "Deposit");

    String ref = "LL-KAFKA-OK-" + UUID.randomUUID();
    PaymentExecutionResult started =
        paymentExecutionService.startPayment(
            new PaymentRequest(
                ref,
                "idem-" + ref,
                customerId,
                customerId,
                "ELECTROCO",
                ServiceCategory.ELECTRICITY,
                new BigDecimal("50.00"),
                "12345678"));
    paymentExecutionService.markSentToBiller(started.payment().id());
    paymentExecutionService.complete(started.payment().id(), "Confirmed");

    await()
        .atMost(Duration.ofSeconds(15))
        .untilAsserted(
            () -> {
              List<NotificationView> views = notificationService.findByPaymentReference(ref);
              assertEquals(2, views.size());
              assertEquals(
                  2, views.stream().filter(v -> v.status() == NotificationStatus.SENT).count());
            });

    mvc.perform(
            get("/api/v1/notifications")
                .header("Authorization", auth.bearer(customerId, "CUSTOMER"))
                .param("paymentReference", ref))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$", hasSize(2)));
  }

  @Test
  void marksSmsUndeliveredAfterThreeFailuresWithoutRollingBackCompletedPayment() {
    smsDispatcher.setSimulateOutage(true);
    UUID customerId = UUID.randomUUID();
    authenticate(customerId, "ROLE_CUSTOMER");
    accountsService.registerAccount(customerId, AccountRole.CUSTOMER, VerificationLevel.BASIC);
    accountsService.creditTopUp(customerId, new BigDecimal("200.00"), "TOPUP-KAFKA-2", "Deposit");

    String ref = "LL-KAFKA-FAIL-" + UUID.randomUUID();
    PaymentExecutionResult started =
        paymentExecutionService.startPayment(
            new PaymentRequest(
                ref,
                "idem-" + ref,
                customerId,
                customerId,
                "ELECTROCO",
                ServiceCategory.ELECTRICITY,
                new BigDecimal("50.00"),
                "12345678"));
    paymentExecutionService.markSentToBiller(started.payment().id());
    PaymentExecutionResult completed =
        paymentExecutionService.complete(started.payment().id(), "Confirmed");
    assertEquals(PaymentStatus.COMPLETED, completed.payment().status());

    await()
        .atMost(Duration.ofSeconds(15))
        .untilAsserted(
            () -> {
              List<NotificationView> views = notificationService.findByPaymentReference(ref);
              assertEquals(2, views.size());
            });

    await()
        .atMost(Duration.ofSeconds(10))
        .pollInterval(Duration.ofMillis(25))
        .untilAsserted(
            () -> {
              retryScheduler.retryDueNotifications();
              List<NotificationView> finalViews = notificationService.findByPaymentReference(ref);
              NotificationView sms =
                  finalViews.stream()
                      .filter(v -> v.channel() == NotificationChannel.SMS)
                      .findFirst()
                      .orElseThrow();
              NotificationView push =
                  finalViews.stream()
                      .filter(v -> v.channel() == NotificationChannel.PUSH)
                      .findFirst()
                      .orElseThrow();
              assertEquals(NotificationStatus.UNDELIVERED, sms.status());
              assertEquals(3, sms.attemptCount());
              assertEquals(NotificationStatus.SENT, push.status());
            });
  }

  private static void authenticate(UUID actorId, String role) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                actorId.toString(), "test", List.of(() -> role)));
  }
}
