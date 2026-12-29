package tech.eyadsharkawy.ledgerlock.e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tech.eyadsharkawy.ledgerlock.accounts.AccountRole;
import tech.eyadsharkawy.ledgerlock.accounts.AccountsService;
import tech.eyadsharkawy.ledgerlock.accounts.WalletSnapshot;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;
import tech.eyadsharkawy.ledgerlock.catalog.BillerCatalogService;
import tech.eyadsharkawy.ledgerlock.catalog.BillerProtocol;
import tech.eyadsharkawy.ledgerlock.catalog.BillerValidationException;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.BillerUpsert;
import tech.eyadsharkawy.ledgerlock.catalog.CatalogDtos.ServiceDto;
import tech.eyadsharkawy.ledgerlock.fees.ServiceCategory;
import tech.eyadsharkawy.ledgerlock.fraud.FraudRejectionCode;
import tech.eyadsharkawy.ledgerlock.payment.PaymentExecutionResult;
import tech.eyadsharkawy.ledgerlock.payment.PaymentExecutionService;
import tech.eyadsharkawy.ledgerlock.payment.PaymentLifecycleService;
import tech.eyadsharkawy.ledgerlock.payment.PaymentRequest;
import tech.eyadsharkawy.ledgerlock.payment.domain.IdempotencyKeyConflictException;
import tech.eyadsharkawy.ledgerlock.payment.domain.InvalidPaymentTransitionException;
import tech.eyadsharkawy.ledgerlock.payment.domain.Payment;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;
import tech.eyadsharkawy.ledgerlock.security.SecurityActorProvider;
import tech.eyadsharkawy.ledgerlock.testsupport.PaymentEventRecorder;
import tech.eyadsharkawy.ledgerlock.testsupport.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class PaymentFinancialLifecycleTests {

  private static final String WALLET_ID_COLUMN = "wallet_id";
  private static final String TOP_UP_REASON = "Cash deposit";
  private static final String BILLER_CONFIRMED_REASON = "Biller confirmed payment";

  @Autowired private AccountsService accountsService;

  @Autowired private BillerCatalogService billerCatalogService;

  @Autowired private PaymentExecutionService paymentExecutionService;

  @Autowired private PaymentLifecycleService paymentLifecycleService;

  @Autowired private SecurityActorProvider actorProvider;

  @Autowired private JdbcTemplate jdbcTemplate;

  @Autowired private PaymentEventRecorder eventRecorder;

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
    eventRecorder.clear();
  }

  @Test
  void holdsFundsAndCreditsAgentCommissionOnlyOnceAfterCompletion() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    UUID agentId = createAccount(AccountRole.AGENT);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(customerId, new BigDecimal("100.00"), "TOPUP-1", TOP_UP_REASON);
    PaymentRequest request = request(customerId, agentId, "idem-commission");

    authenticate(agentId, AccountRole.AGENT);
    PaymentExecutionResult started = paymentExecutionService.startPayment(request);
    WalletSnapshot heldWallet = accountsService.getWallet(customerId);
    assertEquals(PaymentStatus.FUNDS_HELD, started.payment().status());
    assertEquals(new BigDecimal("47.50"), heldWallet.availableBalance());
    assertEquals(new BigDecimal("52.50"), heldWallet.heldBalance());
    assertEquals(new BigDecimal("0.00"), accountsService.getWallet(agentId).availableBalance());

    paymentExecutionService.markSentToBiller(started.payment().id());
    paymentExecutionService.complete(started.payment().id(), BILLER_CONFIRMED_REASON);
    PaymentExecutionResult duplicate =
        paymentExecutionService.complete(started.payment().id(), "Duplicate callback");

    assertEquals(PaymentStatus.COMPLETED, duplicate.payment().status());
    assertTrue(duplicate.duplicate());
    assertEquals(new BigDecimal("0.00"), accountsService.getWallet(customerId).heldBalance());
    assertEquals(new BigDecimal("1.00"), accountsService.getWallet(agentId).availableBalance());
    assertEquals(1L, count("AGENT_COMMISSION", WALLET_ID_COLUMN, walletId(agentId)));
    assertEquals(
        1L,
        countForPayment(
            "FEE_REVENUE", "PLATFORM_FEE_REVENUE", started.payment().paymentReference()));
  }

  @Test
  void releasesFailedPaymentHoldOnlyOnceAndDoesNotPayCommission() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    UUID agentId = createAccount(AccountRole.AGENT);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(customerId, new BigDecimal("100.00"), "TOPUP-2", TOP_UP_REASON);
    authenticate(agentId, AccountRole.AGENT);
    PaymentExecutionResult started =
        paymentExecutionService.startPayment(request(customerId, agentId, "idem-failure"));
    paymentExecutionService.markSentToBiller(started.payment().id());

    PaymentExecutionResult failed =
        paymentExecutionService.fail(started.payment().id(), "Biller refused payment");
    PaymentExecutionResult duplicateFailure =
        paymentExecutionService.fail(started.payment().id(), "Duplicate failure callback");

    assertEquals(PaymentStatus.REFUNDED, failed.payment().status());
    assertFalse(failed.duplicate());
    assertTrue(duplicateFailure.duplicate());
    assertEquals(PaymentStatus.REFUNDED, duplicateFailure.payment().status());
    assertEquals(
        failed.payment().stateHistory().size(), duplicateFailure.payment().stateHistory().size());
    assertEquals(PaymentStatus.FAILED, failed.payment().stateHistory().getLast().fromStatus());
    assertEquals(PaymentStatus.REFUNDED, failed.payment().stateHistory().getLast().toStatus());
    assertEquals(
        new BigDecimal("100.00"), accountsService.getWallet(customerId).availableBalance());
    assertEquals(new BigDecimal("0.00"), accountsService.getWallet(customerId).heldBalance());
    assertEquals(new BigDecimal("0.00"), accountsService.getWallet(agentId).availableBalance());
    assertEquals(1L, count("HOLD", WALLET_ID_COLUMN, walletId(customerId)));
    assertEquals(1L, count("RELEASE", WALLET_ID_COLUMN, walletId(customerId)));
    assertEquals(0L, count("AGENT_COMMISSION", WALLET_ID_COLUMN, walletId(agentId)));
    assertEquals(1, eventRecorder.failed().size());
  }

  @Test
  void replaysIdenticalRequestWithoutAnotherHoldAndRejectsChangedIdentity() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(customerId, new BigDecimal("200.00"), "TOPUP-3", TOP_UP_REASON);
    PaymentRequest request = request(customerId, customerId, "idem-replay");

    PaymentExecutionResult first = paymentExecutionService.startPayment(request);
    WalletSnapshot held = accountsService.getWallet(customerId);
    PaymentExecutionResult replay =
        paymentExecutionService.startPayment(request(customerId, customerId, "idem-replay"));

    assertFalse(first.duplicate());
    assertTrue(replay.duplicate());
    assertEquals(first.payment().id(), replay.payment().id());
    assertEquals(held, accountsService.getWallet(customerId));
    assertEquals(1L, count("HOLD", WALLET_ID_COLUMN, walletId(customerId)));

    PaymentRequest changedAmount =
        requestWithAmount(customerId, customerId, "idem-replay", "55.00");
    assertThrows(
        IdempotencyKeyConflictException.class,
        () -> paymentExecutionService.startPayment(changedAmount));

    PaymentRequest changedTarget =
        new PaymentRequest(
            "LL-" + UUID.randomUUID(),
            "idem-replay",
            customerId,
            customerId,
            "ELECTROCO",
            ServiceCategory.ELECTRICITY,
            new BigDecimal("50.00"),
            "METER-999");
    assertThrows(
        IdempotencyKeyConflictException.class,
        () -> paymentExecutionService.startPayment(changedTarget));
  }

  @Test
  void serializesConcurrentIdenticalPaymentStartsIntoOneHold()
      throws InterruptedException, ExecutionException, TimeoutException {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(
        customerId, new BigDecimal("100.00"), "TOPUP-IDEM-RACE", TOP_UP_REASON);
    PaymentRequest paymentRequest = request(customerId, customerId, "idem-concurrent-start");
    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch start = new CountDownLatch(1);

    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      Future<PaymentExecutionResult> first =
          executor.submit(() -> startConcurrently(paymentRequest, customerId, ready, start));
      Future<PaymentExecutionResult> second =
          executor.submit(() -> startConcurrently(paymentRequest, customerId, ready, start));
      assertTrue(ready.await(10, TimeUnit.SECONDS));
      start.countDown();

      PaymentExecutionResult firstResult = first.get(20, TimeUnit.SECONDS);
      PaymentExecutionResult secondResult = second.get(20, TimeUnit.SECONDS);
      assertEquals(firstResult.payment().id(), secondResult.payment().id());
      assertEquals(PaymentStatus.FUNDS_HELD, firstResult.payment().status());
      assertEquals(PaymentStatus.FUNDS_HELD, secondResult.payment().status());
      assertTrue(firstResult.duplicate() ^ secondResult.duplicate());
    }

    assertEquals(new BigDecimal("47.50"), accountsService.getWallet(customerId).availableBalance());
    assertEquals(new BigDecimal("52.50"), accountsService.getWallet(customerId).heldBalance());
    assertEquals(1L, count("HOLD", WALLET_ID_COLUMN, walletId(customerId)));
    assertEquals(
        1L,
        jdbcTemplate.queryForObject(
            "select count(*) from payments where idempotency_key = ?",
            Long.class,
            paymentRequest.idempotencyKey()));
  }

  @Test
  void supportRefundRestoresPayerAndReversesAgentCommission() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    UUID agentId = createAccount(AccountRole.AGENT);
    UUID supportId = createAccount(AccountRole.SUPPORT);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(customerId, new BigDecimal("100.00"), "TOPUP-4", TOP_UP_REASON);
    authenticate(agentId, AccountRole.AGENT);
    PaymentExecutionResult started =
        paymentExecutionService.startPayment(request(customerId, agentId, "idem-refund"));
    paymentExecutionService.markSentToBiller(started.payment().id());
    paymentExecutionService.complete(started.payment().id(), BILLER_CONFIRMED_REASON);

    authenticate(supportId, AccountRole.SUPPORT);
    UUID paymentId = started.payment().id();
    assertThrows(
        InvalidPaymentTransitionException.class,
        () -> paymentExecutionService.refundCompleted(paymentId, "Approval without request"));

    authenticate(customerId, AccountRole.CUSTOMER);
    Payment requested = paymentExecutionService.requestRefund(paymentId, "Customer claim approved");
    assertEquals(PaymentStatus.REFUND_REQUESTED, requested.status());
    assertEquals(new BigDecimal("47.50"), accountsService.getWallet(customerId).availableBalance());

    authenticate(supportId, AccountRole.SUPPORT);
    PaymentExecutionResult refunded =
        paymentExecutionService.refundCompleted(paymentId, "Customer claim approved");
    PaymentExecutionResult duplicateRefund =
        paymentExecutionService.refundCompleted(paymentId, "Duplicate approval");

    assertEquals(PaymentStatus.REFUNDED, refunded.payment().status());
    assertTrue(duplicateRefund.duplicate());
    assertEquals(
        new BigDecimal("100.00"), accountsService.getWallet(customerId).availableBalance());
    assertEquals(new BigDecimal("0.00"), accountsService.getWallet(agentId).availableBalance());
    assertEquals(1L, count("COMMISSION_REVERSAL", WALLET_ID_COLUMN, walletId(agentId)));
    assertEquals(
        1L,
        countForPayment("REFUND", "PLATFORM_FEE_REVENUE", started.payment().paymentReference()));
    assertEquals(
        1L, countAuditAction("PAYMENT_REFUND_REQUESTED", started.payment().paymentReference()));
    assertEquals(
        1L, countAuditAction("PAYMENT_REFUND_APPROVED", started.payment().paymentReference()));
    assertEquals(1, eventRecorder.refundRequested().size());
    assertEquals(0, eventRecorder.refundRejected().size());
    assertEquals(1, eventRecorder.refunded().size());
  }

  @Test
  void rejectRefundRequestRequiresRefundRequestedStateAndValidReasons() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    UUID supportId = createAccount(AccountRole.SUPPORT);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(
        customerId, new BigDecimal("100.00"), "TOPUP-REJECT-GUARD", TOP_UP_REASON);
    PaymentExecutionResult started =
        paymentExecutionService.startPayment(request(customerId, customerId, "idem-reject-guard"));
    UUID paymentId = started.payment().id();
    String paymentReference = started.payment().paymentReference();
    paymentExecutionService.markSentToBiller(paymentId);

    authenticate(supportId, AccountRole.SUPPORT);
    assertThrows(
        InvalidPaymentTransitionException.class,
        () -> paymentExecutionService.rejectRefundRequest(paymentId, "Not requested yet"));
    assertEquals(
        PaymentStatus.SENT_TO_BILLER, paymentLifecycleService.getPayment(paymentId).status());
    assertEquals(new BigDecimal("52.50"), accountsService.getWallet(customerId).heldBalance());
    assertEquals(0L, countAuditAction("PAYMENT_REFUND_REJECTED", paymentReference));
    assertTrue(eventRecorder.refundRejected().isEmpty());

    paymentExecutionService.markUnknown(paymentId, "Biller timeout");
    assertThrows(
        InvalidPaymentTransitionException.class,
        () -> paymentExecutionService.rejectRefundRequest(paymentId, "Still unknown"));
    assertEquals(PaymentStatus.UNKNOWN, paymentLifecycleService.getPayment(paymentId).status());
    assertEquals(new BigDecimal("52.50"), accountsService.getWallet(customerId).heldBalance());

    paymentExecutionService.complete(paymentId, BILLER_CONFIRMED_REASON);
    assertThrows(
        InvalidPaymentTransitionException.class,
        () -> paymentExecutionService.rejectRefundRequest(paymentId, "Already completed"));

    authenticate(customerId, AccountRole.CUSTOMER);
    assertThrows(
        IllegalArgumentException.class,
        () -> paymentExecutionService.requestRefund(paymentId, "   "));
    assertThrows(
        IllegalArgumentException.class,
        () -> paymentExecutionService.requestRefund(paymentId, null));

    paymentExecutionService.requestRefund(paymentId, "Duplicate bill");
    assertThrows(
        InvalidPaymentTransitionException.class,
        () -> paymentExecutionService.requestRefund(paymentId, "Different reason"));
    assertThrows(
        IllegalArgumentException.class,
        () -> paymentExecutionService.requestRefund(paymentId, "  "));

    authenticate(supportId, AccountRole.SUPPORT);
    assertThrows(
        IllegalArgumentException.class,
        () -> paymentExecutionService.rejectRefundRequest(paymentId, "   "));
    assertThrows(
        IllegalArgumentException.class,
        () -> paymentExecutionService.rejectRefundRequest(paymentId, null));
    assertEquals(
        PaymentStatus.REFUND_REQUESTED, paymentLifecycleService.getPayment(paymentId).status());
  }

  @Test
  void rejectsSupportRefundApprovalOnFailedHoldReleasePayment() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    UUID supportId = createAccount(AccountRole.SUPPORT);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(
        customerId, new BigDecimal("100.00"), "TOPUP-FAILED-REFUND", TOP_UP_REASON);
    PaymentExecutionResult started =
        paymentExecutionService.startPayment(request(customerId, customerId, "idem-failed-refund"));
    UUID paymentId = started.payment().id();
    paymentExecutionService.markSentToBiller(paymentId);
    paymentExecutionService.fail(paymentId, "Biller refused");

    authenticate(supportId, AccountRole.SUPPORT);
    assertThrows(
        InvalidPaymentTransitionException.class,
        () ->
            paymentExecutionService.refundCompleted(paymentId, "Should not replay failed release"));
  }

  @Test
  void refundRequestPreservesDailyLimitAndBlocksAgentInitiator() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    UUID agentId = createAccount(AccountRole.AGENT);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(
        customerId, new BigDecimal("10000.00"), "TOPUP-REFUND-DAILY", TOP_UP_REASON);

    authenticate(agentId, AccountRole.AGENT);
    PaymentExecutionResult started =
        paymentExecutionService.startPayment(
            requestWithAmount(customerId, agentId, "idem-refund-daily-1", "4800.00"));
    UUID paymentId = started.payment().id();
    paymentExecutionService.markSentToBiller(paymentId);
    paymentExecutionService.complete(paymentId, BILLER_CONFIRMED_REASON);

    assertThrows(
        AccessDeniedException.class,
        () -> paymentExecutionService.requestRefund(paymentId, "Agent cannot request"));

    authenticate(customerId, AccountRole.CUSTOMER);
    Payment requested = paymentExecutionService.requestRefund(paymentId, "Customer dispute");
    assertEquals(PaymentStatus.REFUND_REQUESTED, requested.status());

    PaymentExecutionResult overLimit =
        paymentExecutionService.startPayment(
            requestWithAmount(customerId, customerId, "idem-refund-daily-2", "201.00"));
    assertEquals(PaymentStatus.REJECTED, overLimit.payment().status());
    assertEquals(
        FraudRejectionCode.DAILY_LIMIT_EXCEEDED, overLimit.rejection().orElseThrow().code());
    assertEquals(new BigDecimal("0.00"), accountsService.getWallet(customerId).heldBalance());
  }

  @Test
  void allowsCustomerToRequestAgainAfterSupportRejectsWithoutPostingMoney() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    UUID supportId = createAccount(AccountRole.SUPPORT);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(
        customerId, new BigDecimal("100.00"), "TOPUP-REFUND-REJECT", TOP_UP_REASON);
    PaymentExecutionResult started =
        paymentExecutionService.startPayment(request(customerId, customerId, "idem-refund-reject"));
    paymentExecutionService.markSentToBiller(started.payment().id());
    paymentExecutionService.complete(started.payment().id(), BILLER_CONFIRMED_REASON);

    Payment requested =
        paymentExecutionService.requestRefund(started.payment().id(), "Incorrect biller charge");
    Payment duplicateRequest =
        paymentExecutionService.requestRefund(started.payment().id(), "Incorrect biller charge");
    assertEquals(PaymentStatus.REFUND_REQUESTED, duplicateRequest.status());
    UUID paymentId = started.payment().id();
    PaymentExecutionResult duplicateCompletion =
        paymentExecutionService.complete(paymentId, "Delayed duplicate biller callback");
    assertTrue(duplicateCompletion.duplicate());
    assertEquals(PaymentStatus.REFUND_REQUESTED, duplicateCompletion.payment().status());
    assertThrows(
        AccessDeniedException.class,
        () -> paymentExecutionService.rejectRefundRequest(paymentId, "Customer cannot reject"));
    assertThrows(
        AccessDeniedException.class,
        () -> paymentExecutionService.refundCompleted(paymentId, "Customer cannot approve"));

    authenticate(supportId, AccountRole.SUPPORT);
    Payment rejected =
        paymentExecutionService.rejectRefundRequest(paymentId, "Biller confirms charge");

    assertEquals(PaymentStatus.COMPLETED, rejected.status());
    assertEquals(new BigDecimal("47.50"), accountsService.getWallet(customerId).availableBalance());
    assertEquals(0L, count("REFUND", WALLET_ID_COLUMN, walletId(customerId)));
    assertEquals(
        1L, countAuditAction("PAYMENT_REFUND_REJECTED", started.payment().paymentReference()));
    assertEquals(1, eventRecorder.refundRequested().size());
    assertEquals(1, eventRecorder.refundRejected().size());

    authenticate(customerId, AccountRole.CUSTOMER);
    paymentExecutionService.requestRefund(paymentId, "Additional supporting evidence");
    authenticate(supportId, AccountRole.SUPPORT);
    PaymentExecutionResult refunded =
        paymentExecutionService.refundCompleted(paymentId, "Support approved appeal");

    assertEquals(PaymentStatus.REFUNDED, refunded.payment().status());
    assertEquals(
        new BigDecimal("100.00"), accountsService.getWallet(customerId).availableBalance());
    assertEquals(1L, count("REFUND", WALLET_ID_COLUMN, walletId(customerId)));
    assertEquals(duplicateRequest.id(), requested.id());
    assertEquals(2, eventRecorder.refundRequested().size());
    assertEquals(1, eventRecorder.refunded().size());
  }

  @Test
  void refundRequestIsLimitedToThePayerAndCannotBeRequestedBeforeCompletion() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    UUID otherCustomerId = createAccount(AccountRole.CUSTOMER);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(
        customerId, new BigDecimal("100.00"), "TOPUP-REFUND-AUTH", TOP_UP_REASON);
    PaymentExecutionResult started =
        paymentExecutionService.startPayment(request(customerId, customerId, "idem-refund-auth"));

    UUID paymentId = started.payment().id();
    assertThrows(
        InvalidPaymentTransitionException.class,
        () -> paymentExecutionService.requestRefund(paymentId, "Not completed"));

    authenticate(otherCustomerId, AccountRole.CUSTOMER);
    assertThrows(
        AccessDeniedException.class,
        () -> paymentExecutionService.requestRefund(paymentId, "Other customer's payment"));
    assertEquals(PaymentStatus.FUNDS_HELD, paymentLifecycleService.getPayment(paymentId).status());
  }

  @Test
  void neverRefundsAnUnknownPayment() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(customerId, new BigDecimal("100.00"), "TOPUP-5", TOP_UP_REASON);
    PaymentExecutionResult started =
        paymentExecutionService.startPayment(request(customerId, customerId, "idem-unknown"));
    paymentExecutionService.markSentToBiller(started.payment().id());
    paymentLifecycleService.transitionPayment(
        started.payment().id(), PaymentStatus.UNKNOWN, "Biller timeout");

    authenticate(createAccount(AccountRole.SUPPORT), AccountRole.SUPPORT);
    UUID paymentId = started.payment().id();
    assertThrows(
        InvalidPaymentTransitionException.class,
        () -> paymentExecutionService.refundCompleted(paymentId, "Unresolved payment"));
    assertEquals(new BigDecimal("52.50"), accountsService.getWallet(customerId).heldBalance());
  }

  @Test
  void rejectsDailyLimitExceededBeforeHoldingFunds() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(customerId, new BigDecimal("10000.00"), "TOPUP-6", TOP_UP_REASON);

    PaymentExecutionResult first =
        paymentExecutionService.startPayment(
            requestWithAmount(customerId, customerId, "idem-daily-first", "4800.00"));
    paymentExecutionService.markSentToBiller(first.payment().id());
    paymentExecutionService.complete(first.payment().id(), BILLER_CONFIRMED_REASON);

    PaymentExecutionResult overLimit =
        paymentExecutionService.startPayment(
            requestWithAmount(customerId, customerId, "idem-daily-over", "201.00"));

    assertEquals(PaymentStatus.REJECTED, overLimit.payment().status());
    assertEquals(
        FraudRejectionCode.DAILY_LIMIT_EXCEEDED, overLimit.rejection().orElseThrow().code());
    assertEquals(new BigDecimal("0.00"), accountsService.getWallet(customerId).heldBalance());
  }

  @Test
  void serializesConcurrentPaymentsAgainstTheDailyPrincipalLimit()
      throws InterruptedException, ExecutionException, TimeoutException {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(
        customerId, new BigDecimal("7000.00"), "TOPUP-DAILY-RACE", TOP_UP_REASON);
    PaymentRequest firstRequest =
        requestWithAmount(customerId, customerId, "idem-daily-race-1", "3000.00");
    PaymentRequest secondRequest =
        requestWithAmount(customerId, customerId, "idem-daily-race-2", "3000.00");
    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch start = new CountDownLatch(1);

    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      Future<PaymentExecutionResult> first =
          executor.submit(() -> startConcurrently(firstRequest, customerId, ready, start));
      Future<PaymentExecutionResult> second =
          executor.submit(() -> startConcurrently(secondRequest, customerId, ready, start));
      assertTrue(ready.await(10, TimeUnit.SECONDS));
      start.countDown();

      PaymentExecutionResult firstResult = first.get(20, TimeUnit.SECONDS);
      PaymentExecutionResult secondResult = second.get(20, TimeUnit.SECONDS);
      List<PaymentExecutionResult> results = List.of(firstResult, secondResult);
      assertEquals(
          1L,
          results.stream()
              .filter(result -> result.payment().status() == PaymentStatus.FUNDS_HELD)
              .count());
      PaymentExecutionResult rejected =
          results.stream()
              .filter(result -> result.payment().status() == PaymentStatus.REJECTED)
              .findFirst()
              .orElseThrow();
      assertEquals(
          FraudRejectionCode.DAILY_LIMIT_EXCEEDED, rejected.rejection().orElseThrow().code());
    }

    assertEquals(new BigDecimal("3002.50"), accountsService.getWallet(customerId).heldBalance());
    assertEquals(1L, count("HOLD", WALLET_ID_COLUMN, walletId(customerId)));
    assertEquals(
        new BigDecimal("3000.00"),
        jdbcTemplate.queryForObject(
            "select coalesce(sum(bill_amount), 0) from payments "
                + "where payer_user_id = ? and status in ('FUNDS_HELD', 'SENT_TO_BILLER', "
                + "'UNKNOWN', 'COMPLETED', 'REFUND_REQUESTED')",
            BigDecimal.class,
            customerId));
  }

  @Test
  void blocksCustomerOnSixthDistinctAttemptWithinVelocityWindow() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(customerId, new BigDecimal("1000.00"), "TOPUP-7", TOP_UP_REASON);

    for (int attempt = 1; attempt <= 5; attempt++) {
      PaymentExecutionResult result =
          paymentExecutionService.startPayment(
              requestWithAmount(customerId, customerId, "idem-velocity-" + attempt, "10.00"));
      assertEquals(PaymentStatus.FUNDS_HELD, result.payment().status());
    }
    PaymentExecutionResult sixth =
        paymentExecutionService.startPayment(
            requestWithAmount(customerId, customerId, "idem-velocity-6", "10.00"));

    assertEquals(PaymentStatus.REJECTED, sixth.payment().status());
    assertEquals(
        FraudRejectionCode.VELOCITY_LIMIT_EXCEEDED, sixth.rejection().orElseThrow().code());
    assertNotNull(accountsService.getAccount(customerId).velocityBlockedUntil());
    assertEquals(new BigDecimal("62.50"), accountsService.getWallet(customerId).heldBalance());
    assertEquals(5L, count("HOLD", WALLET_ID_COLUMN, walletId(customerId)));
    assertEquals(
        1L,
        jdbcTemplate.queryForObject(
            "select count(*) from payments where payer_user_id = ? and status = 'REJECTED'",
            Long.class,
            customerId));
  }

  @Test
  void serializesConcurrentCompletionCallbacksAndPaysCommissionOnce()
      throws InterruptedException, ExecutionException, TimeoutException {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    UUID agentId = createAccount(AccountRole.AGENT);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(customerId, new BigDecimal("100.00"), "TOPUP-8", TOP_UP_REASON);
    authenticate(agentId, AccountRole.AGENT);
    PaymentExecutionResult started =
        paymentExecutionService.startPayment(
            request(customerId, agentId, "idem-concurrent-complete"));
    paymentExecutionService.markSentToBiller(started.payment().id());

    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch start = new CountDownLatch(1);
    try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
      Future<PaymentExecutionResult> first =
          executor.submit(
              () -> completeConcurrently(started.payment().id(), agentId, ready, start));
      Future<PaymentExecutionResult> second =
          executor.submit(
              () -> completeConcurrently(started.payment().id(), agentId, ready, start));
      assertTrue(ready.await(10, TimeUnit.SECONDS));
      start.countDown();

      PaymentExecutionResult firstResult = first.get(20, TimeUnit.SECONDS);
      PaymentExecutionResult secondResult = second.get(20, TimeUnit.SECONDS);
      assertEquals(firstResult.payment().id(), secondResult.payment().id());
      assertTrue(firstResult.duplicate() ^ secondResult.duplicate());
    }

    assertEquals(new BigDecimal("1.00"), accountsService.getWallet(agentId).availableBalance());
    assertEquals(1L, count("AGENT_COMMISSION", WALLET_ID_COLUMN, walletId(agentId)));
  }

  @Test
  void recoversAgentCommissionShortfallFromSubsequentCommission() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    UUID agentId = createAccount(AccountRole.AGENT);
    UUID supportId = createAccount(AccountRole.SUPPORT);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(customerId, new BigDecimal("500.00"), "TOPUP-9", TOP_UP_REASON);

    authenticate(agentId, AccountRole.AGENT);
    PaymentExecutionResult first =
        paymentExecutionService.startPayment(request(customerId, agentId, "idem-rec-1"));
    paymentExecutionService.markSentToBiller(first.payment().id());
    paymentExecutionService.complete(first.payment().id(), BILLER_CONFIRMED_REASON);

    accountsService.placeHold(agentId, new BigDecimal("0.75"), "AGENT-SPEND", "Agent cashout");
    accountsService.captureHold(agentId, new BigDecimal("0.75"), "AGENT-SPEND", "Agent settled");

    authenticate(customerId, AccountRole.CUSTOMER);
    paymentExecutionService.requestRefund(first.payment().id(), "Partial reversal shortfall");
    authenticate(supportId, AccountRole.SUPPORT);
    paymentExecutionService.refundCompleted(first.payment().id(), "Partial reversal shortfall");
    assertEquals(new BigDecimal("0.00"), accountsService.getWallet(agentId).availableBalance());

    authenticate(agentId, AccountRole.AGENT);
    PaymentExecutionResult second =
        paymentExecutionService.startPayment(request(customerId, agentId, "idem-rec-2"));
    paymentExecutionService.markSentToBiller(second.payment().id());
    paymentExecutionService.complete(second.payment().id(), BILLER_CONFIRMED_REASON);

    assertEquals(new BigDecimal("0.25"), accountsService.getWallet(agentId).availableBalance());
    assertEquals(
        1L,
        countForPayment(
            "COMMISSION_RECOVERY",
            "AGENT_COMMISSION_RECEIVABLE:" + agentId,
            second.payment().paymentReference()));
  }

  @Test
  void enforcesSettlementAuthorizationSystemContextManualBlockAndEvents() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    UUID outsiderId = createAccount(AccountRole.CUSTOMER);
    UUID supportId = createAccount(AccountRole.SUPPORT);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(customerId, new BigDecimal("300.00"), "TOPUP-10", TOP_UP_REASON);

    PaymentExecutionResult first =
        paymentExecutionService.startPayment(request(customerId, customerId, "idem-auth-1"));
    UUID firstId = first.payment().id();
    paymentExecutionService.markSentToBiller(firstId);

    authenticate(outsiderId, AccountRole.CUSTOMER);
    assertThrows(
        AccessDeniedException.class,
        () -> paymentExecutionService.complete(firstId, "Unauthorized"));
    assertThrows(
        AccessDeniedException.class, () -> paymentExecutionService.fail(firstId, "Unauthorized"));

    SecurityContextHolder.clearContext();
    actorProvider.runAsSystem(() -> paymentExecutionService.complete(firstId, "System callback"));
    assertEquals(1, eventRecorder.completed().size());
    assertEquals(
        first.payment().paymentReference(),
        eventRecorder.completed().getFirst().paymentReference());

    authenticate(customerId, AccountRole.CUSTOMER);
    paymentExecutionService.requestRefund(firstId, "Customer requested refund");
    authenticate(supportId, AccountRole.SUPPORT);
    paymentExecutionService.refundCompleted(firstId, "Customer requested refund");
    assertEquals(1, eventRecorder.refunded().size());

    accountsService.setManualBlock(customerId, true, "Fraud investigation");
    authenticate(customerId, AccountRole.CUSTOMER);
    PaymentExecutionResult blocked =
        paymentExecutionService.startPayment(request(customerId, customerId, "idem-blocked"));
    assertEquals(PaymentStatus.REJECTED, blocked.payment().status());
    assertEquals(
        FraudRejectionCode.ACCOUNT_MANUALLY_BLOCKED, blocked.rejection().orElseThrow().code());

    authenticate(supportId, AccountRole.SUPPORT);
    accountsService.setManualBlock(customerId, false, "Cleared");

    authenticate(customerId, AccountRole.CUSTOMER);
    PaymentExecutionResult second =
        paymentExecutionService.startPayment(request(customerId, customerId, "idem-fail-ev"));
    paymentExecutionService.markSentToBiller(second.payment().id());
    paymentExecutionService.fail(second.payment().id(), "Biller refused");
    assertEquals(1, eventRecorder.failed().size());
    assertEquals(
        second.payment().paymentReference(), eventRecorder.failed().getFirst().paymentReference());
  }

  @Test
  void rejectsDisabledBillerAndEnforcesServiceSpecificLimits() {
    String billerCode = "TESTUTIL_" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    billerCatalogService.create(
        new BillerUpsert(billerCode, "Test Utility", BillerProtocol.REST_JSON));
    billerCatalogService.addService(
        billerCode,
        new ServiceDto(
            "ELECTRICITY",
            "Test Electricity",
            new BigDecimal("20.00"),
            new BigDecimal("500.00"),
            true,
            List.of()));

    UUID customerId = createAccount(AccountRole.CUSTOMER);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(customerId, new BigDecimal("1000.00"), "TOPUP-11", TOP_UP_REASON);

    PaymentExecutionResult belowServiceMin =
        paymentExecutionService.startPayment(
            requestForBiller(customerId, "idem-svc-min", billerCode, "19.99"));
    assertEquals(PaymentStatus.REJECTED, belowServiceMin.payment().status());
    assertEquals(
        FraudRejectionCode.SINGLE_LIMIT_EXCEEDED, belowServiceMin.rejection().orElseThrow().code());

    PaymentExecutionResult aboveServiceMax =
        paymentExecutionService.startPayment(
            requestForBiller(customerId, "idem-svc-max", billerCode, "500.01"));
    assertEquals(PaymentStatus.REJECTED, aboveServiceMax.payment().status());
    assertEquals(
        FraudRejectionCode.SINGLE_LIMIT_EXCEEDED, aboveServiceMax.rejection().orElseThrow().code());

    billerCatalogService.setActive(billerCode, false);
    PaymentRequest disabledRequest =
        requestForBiller(customerId, "idem-svc-disabled", billerCode, "50.00");
    assertThrows(
        BillerValidationException.class,
        () -> paymentExecutionService.startPayment(disabledRequest));
  }

  private UUID createAccount(AccountRole role) {
    UUID id = UUID.randomUUID();
    authenticate(id, role);
    accountsService.registerAccount(id, role, VerificationLevel.BASIC);
    return id;
  }

  private static PaymentRequest request(UUID customerId, UUID initiatorId, String key) {
    return requestWithAmount(customerId, initiatorId, key, "50.00");
  }

  private static PaymentRequest requestWithAmount(
      UUID customerId, UUID initiatorId, String key, String amount) {
    return new PaymentRequest(
        "LL-" + UUID.randomUUID(),
        key,
        customerId,
        initiatorId,
        "ELECTROCO",
        ServiceCategory.ELECTRICITY,
        new BigDecimal(amount),
        "METER-123");
  }

  private static PaymentRequest requestForBiller(
      UUID customerId, String key, String billerCode, String amount) {
    return new PaymentRequest(
        "LL-" + UUID.randomUUID(),
        key,
        customerId,
        customerId,
        billerCode,
        ServiceCategory.ELECTRICITY,
        new BigDecimal(amount),
        "METER-123");
  }

  private void authenticate(UUID actorId, AccountRole role) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(
                actorId.toString(), "test", List.of(() -> "ROLE_" + role.name())));
  }

  private UUID walletId(UUID userId) {
    return accountsService.getWallet(userId).id();
  }

  private PaymentExecutionResult completeConcurrently(
      UUID paymentId, UUID agentId, CountDownLatch ready, CountDownLatch start)
      throws InterruptedException {
    authenticate(agentId, AccountRole.AGENT);
    try {
      ready.countDown();
      if (!start.await(10, TimeUnit.SECONDS)) {
        throw new AssertionError("Concurrent callbacks did not start in time");
      }
      return paymentExecutionService.complete(paymentId, "Concurrent biller callback");
    } finally {
      SecurityContextHolder.clearContext();
    }
  }

  private PaymentExecutionResult startConcurrently(
      PaymentRequest request, UUID customerId, CountDownLatch ready, CountDownLatch start)
      throws InterruptedException {
    authenticate(customerId, AccountRole.CUSTOMER);
    try {
      ready.countDown();
      if (!start.await(10, TimeUnit.SECONDS)) {
        throw new AssertionError("Concurrent payment requests did not start in time");
      }
      return paymentExecutionService.startPayment(request);
    } finally {
      SecurityContextHolder.clearContext();
    }
  }

  private long count(String type, String column, Object value) {
    String sql = "select count(*) from ledger_entries where entry_type = ? and " + column + " = ?";
    Long result = jdbcTemplate.queryForObject(sql, Long.class, type, value);
    return result == null ? 0L : result;
  }

  private long countForPayment(String type, String accountCode, String paymentReference) {
    Long result =
        jdbcTemplate.queryForObject(
            "select count(*) from ledger_entries where entry_type = ? "
                + "and account_code = ? and payment_reference = ?",
            Long.class,
            type,
            accountCode,
            paymentReference);
    return result == null ? 0L : result;
  }

  private long countAuditAction(String action, String paymentReference) {
    Long result =
        jdbcTemplate.queryForObject(
            "select count(*) from audit_logs where action = ? and entity_id = ?",
            Long.class,
            action,
            paymentReference);
    return result == null ? 0L : result;
  }
}
