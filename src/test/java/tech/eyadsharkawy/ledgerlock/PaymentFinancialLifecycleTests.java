package tech.eyadsharkawy.ledgerlock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tech.eyadsharkawy.ledgerlock.accounts.AccountRole;
import tech.eyadsharkawy.ledgerlock.accounts.AccountsService;
import tech.eyadsharkawy.ledgerlock.accounts.WalletSnapshot;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;
import tech.eyadsharkawy.ledgerlock.fees.ServiceCategory;
import tech.eyadsharkawy.ledgerlock.fraud.FraudRejectionCode;
import tech.eyadsharkawy.ledgerlock.payment.PaymentExecutionResult;
import tech.eyadsharkawy.ledgerlock.payment.PaymentExecutionService;
import tech.eyadsharkawy.ledgerlock.payment.PaymentLifecycleService;
import tech.eyadsharkawy.ledgerlock.payment.PaymentRequest;
import tech.eyadsharkawy.ledgerlock.payment.domain.InvalidPaymentTransitionException;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class PaymentFinancialLifecycleTests {

  @Autowired private AccountsService accountsService;

  @Autowired private PaymentExecutionService paymentExecutionService;

  @Autowired private PaymentLifecycleService paymentLifecycleService;

  @Autowired private JdbcTemplate jdbcTemplate;

  @AfterEach
  void clearSecurityContext() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void holdsFundsAndCreditsAgentCommissionOnlyOnceAfterCompletion() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    UUID agentId = createAccount(AccountRole.AGENT);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(customerId, new BigDecimal("100.00"), "TOPUP-1", "Cash deposit");
    PaymentRequest request = request(customerId, agentId, "idem-commission");

    authenticate(agentId, AccountRole.AGENT);
    PaymentExecutionResult started = paymentExecutionService.startPayment(request);
    WalletSnapshot heldWallet = accountsService.getWallet(customerId);
    assertEquals(PaymentStatus.FUNDS_HELD, started.payment().status());
    assertEquals(new BigDecimal("47.50"), heldWallet.availableBalance());
    assertEquals(new BigDecimal("52.50"), heldWallet.heldBalance());
    assertEquals(new BigDecimal("0.00"), accountsService.getWallet(agentId).availableBalance());

    paymentExecutionService.markSentToBiller(started.payment().id());
    paymentExecutionService.complete(started.payment().id(), "Biller confirmed payment");
    PaymentExecutionResult duplicate =
        paymentExecutionService.complete(started.payment().id(), "Duplicate callback");

    assertEquals(PaymentStatus.COMPLETED, duplicate.payment().status());
    assertTrue(duplicate.duplicate());
    assertEquals(new BigDecimal("0.00"), accountsService.getWallet(customerId).heldBalance());
    assertEquals(new BigDecimal("1.00"), accountsService.getWallet(agentId).availableBalance());
    assertEquals(1L, count("AGENT_COMMISSION", "wallet_id", walletId(agentId)));
    assertEquals(
        1L,
        countForPayment(
            "FEE_REVENUE", "PLATFORM_FEE_REVENUE", started.payment().paymentReference()));
  }

  @Test
  void releasesFailedPaymentHoldAndDoesNotPayCommission() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    UUID agentId = createAccount(AccountRole.AGENT);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(customerId, new BigDecimal("100.00"), "TOPUP-2", "Cash deposit");
    authenticate(agentId, AccountRole.AGENT);
    PaymentExecutionResult started =
        paymentExecutionService.startPayment(request(customerId, agentId, "idem-failure"));
    paymentExecutionService.markSentToBiller(started.payment().id());

    PaymentExecutionResult failed =
        paymentExecutionService.fail(started.payment().id(), "Biller refused payment");

    assertEquals(PaymentStatus.REFUNDED, failed.payment().status());
    assertEquals(
        new BigDecimal("100.00"), accountsService.getWallet(customerId).availableBalance());
    assertEquals(new BigDecimal("0.00"), accountsService.getWallet(agentId).availableBalance());
    assertEquals(0L, count("AGENT_COMMISSION", "wallet_id", walletId(agentId)));
  }

  @Test
  void replaysIdenticalRequestWithoutAnotherHoldAndRejectsChangedIdentity() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(customerId, new BigDecimal("200.00"), "TOPUP-3", "Cash deposit");
    PaymentRequest request = request(customerId, customerId, "idem-replay");

    PaymentExecutionResult first = paymentExecutionService.startPayment(request);
    WalletSnapshot held = accountsService.getWallet(customerId);
    PaymentExecutionResult replay = paymentExecutionService.startPayment(request);

    assertFalse(first.duplicate());
    assertTrue(replay.duplicate());
    assertEquals(first.payment().id(), replay.payment().id());
    assertEquals(held, accountsService.getWallet(customerId));
    assertEquals(1L, count("HOLD", "wallet_id", walletId(customerId)));
  }

  @Test
  void supportRefundRestoresPayerAndReversesAgentCommission() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    UUID agentId = createAccount(AccountRole.AGENT);
    UUID supportId = createAccount(AccountRole.SUPPORT);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(customerId, new BigDecimal("100.00"), "TOPUP-4", "Cash deposit");
    authenticate(agentId, AccountRole.AGENT);
    PaymentExecutionResult started =
        paymentExecutionService.startPayment(request(customerId, agentId, "idem-refund"));
    paymentExecutionService.markSentToBiller(started.payment().id());
    paymentExecutionService.complete(started.payment().id(), "Biller confirmed payment");

    authenticate(supportId, AccountRole.SUPPORT);
    PaymentExecutionResult refunded =
        paymentExecutionService.refundCompleted(started.payment().id(), "Customer claim approved");

    assertEquals(PaymentStatus.REFUNDED, refunded.payment().status());
    assertEquals(
        new BigDecimal("100.00"), accountsService.getWallet(customerId).availableBalance());
    assertEquals(new BigDecimal("0.00"), accountsService.getWallet(agentId).availableBalance());
    assertEquals(1L, count("COMMISSION_REVERSAL", "wallet_id", walletId(agentId)));
  }

  @Test
  void neverRefundsAnUnknownPayment() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(customerId, new BigDecimal("100.00"), "TOPUP-5", "Cash deposit");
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
    accountsService.creditTopUp(customerId, new BigDecimal("10000.00"), "TOPUP-6", "Cash deposit");

    PaymentExecutionResult first =
        paymentExecutionService.startPayment(
            requestWithAmount(customerId, customerId, "idem-daily-first", "4800.00"));
    paymentExecutionService.markSentToBiller(first.payment().id());
    paymentExecutionService.complete(first.payment().id(), "Biller confirmed payment");

    PaymentExecutionResult overLimit =
        paymentExecutionService.startPayment(
            requestWithAmount(customerId, customerId, "idem-daily-over", "201.00"));

    assertEquals(PaymentStatus.REJECTED, overLimit.payment().status());
    assertEquals(
        FraudRejectionCode.DAILY_LIMIT_EXCEEDED, overLimit.rejection().orElseThrow().code());
    assertEquals(new BigDecimal("0.00"), accountsService.getWallet(customerId).heldBalance());
  }

  @Test
  void serializesConcurrentPaymentsAgainstTheDailyPrincipalLimit() throws Exception {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(
        customerId, new BigDecimal("7000.00"), "TOPUP-DAILY-RACE", "Deposit");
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
    assertEquals(1L, count("HOLD", "wallet_id", walletId(customerId)));
    assertEquals(
        new BigDecimal("3000.00"),
        jdbcTemplate.queryForObject(
            "select coalesce(sum(bill_amount), 0) from payments "
                + "where payer_user_id = ? and status in ('FUNDS_HELD', 'SENT_TO_BILLER', "
                + "'UNKNOWN', 'COMPLETED')",
            BigDecimal.class,
            customerId));
  }

  @Test
  void blocksCustomerOnSixthDistinctAttemptWithinVelocityWindow() {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(customerId, new BigDecimal("1000.00"), "TOPUP-7", "Cash deposit");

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
    assertTrue(accountsService.getAccount(customerId).velocityBlockedUntil() != null);
    assertEquals(new BigDecimal("62.50"), accountsService.getWallet(customerId).heldBalance());
  }

  @Test
  void serializesConcurrentCompletionCallbacksAndPaysCommissionOnce() throws Exception {
    UUID customerId = createAccount(AccountRole.CUSTOMER);
    UUID agentId = createAccount(AccountRole.AGENT);
    authenticate(customerId, AccountRole.CUSTOMER);
    accountsService.creditTopUp(customerId, new BigDecimal("100.00"), "TOPUP-8", "Cash deposit");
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
    assertEquals(1L, count("AGENT_COMMISSION", "wallet_id", walletId(agentId)));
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
      UUID paymentId, UUID agentId, CountDownLatch ready, CountDownLatch start) throws Exception {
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
      throws Exception {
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
}
