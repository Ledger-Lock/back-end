package tech.eyadsharkawy.ledgerlock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import tech.eyadsharkawy.ledgerlock.accounts.AccountRole;
import tech.eyadsharkawy.ledgerlock.accounts.AccountsService;
import tech.eyadsharkawy.ledgerlock.accounts.TopUpMethod;
import tech.eyadsharkawy.ledgerlock.accounts.WalletSnapshot;
import tech.eyadsharkawy.ledgerlock.accounts.domain.InsufficientFundsException;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class WalletConcurrencyTests {

  private static final UUID SYSTEM_ACTOR_ID =
      UUID.fromString("00000000-0000-0000-0000-000000000001");
  private static final long FUTURE_TIMEOUT_SECONDS = 30L;

  @Autowired private AccountsService accountsService;
  @Autowired private LedgerInvariantVerifier verifier;
  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  void overspendRaceAllowsOnlyThreeOfTwentyConcurrentHolds() throws Exception {
    UUID userId = registerCustomerWithBalance(new BigDecimal("100.00"), "OVERSPEND");

    List<Boolean> results =
        runConcurrent(
            20,
            i ->
                asActor(
                    userId,
                    "CUSTOMER",
                    () ->
                        accountsService.tryPlaceHold(
                            userId,
                            new BigDecimal("30.00"),
                            "OVR-" + userId.toString().substring(0, 8) + "-" + i,
                            "Concurrent hold " + i)));

    long succeeded = results.stream().filter(Boolean::booleanValue).count();
    assertThat(succeeded).isEqualTo(3L);

    WalletSnapshot wallet = accountsService.getWallet(userId);
    assertThat(wallet.availableBalance()).isEqualByComparingTo("10.00");
    assertThat(wallet.heldBalance()).isEqualByComparingTo("90.00");

    Integer holdRows =
        jdbcTemplate.queryForObject(
            "SELECT count(*) FROM ledger_entries WHERE wallet_id = ? AND entry_type = 'HOLD'",
            Integer.class,
            wallet.id());
    assertThat(holdRows).isEqualTo(3);

    verifier.verifyAll(List.of(userId));
  }

  @Test
  void sameReferenceHoldRaceCreatesExactlyOneHoldAndRejectsOthers() throws Exception {
    UUID userId = registerCustomerWithBalance(new BigDecimal("200.00"), "SAME-HOLD");
    String reference = "SAME-REF-" + UUID.randomUUID().toString().substring(0, 12);
    AtomicInteger successCount = new AtomicInteger();
    List<RuntimeException> failures = new ArrayList<>();

    runConcurrent(
        10,
        i -> {
          try {
            asActor(
                userId,
                "CUSTOMER",
                () ->
                    accountsService.placeHold(
                        userId, new BigDecimal("25.00"), reference, "Same reference race"));
            successCount.incrementAndGet();
          } catch (RuntimeException ex) {
            synchronized (failures) {
              failures.add(ex);
            }
          }
          return null;
        });

    assertThat(successCount.get()).isEqualTo(1);
    assertThat(failures)
        .hasSize(9)
        .allSatisfy(
            ex ->
                assertThat(ex)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Hold already exists"));

    WalletSnapshot wallet = accountsService.getWallet(userId);
    assertThat(wallet.availableBalance()).isEqualByComparingTo("175.00");
    assertThat(wallet.heldBalance()).isEqualByComparingTo("25.00");
    verifier.verifyAll(List.of(userId));
  }

  @RepeatedTest(10)
  void releaseVersusCaptureRaceHasExactlyOneWinner() throws Exception {
    UUID userId = registerCustomerWithBalance(new BigDecimal("100.00"), "REL-CAP");
    String reference = "RC-" + UUID.randomUUID().toString().substring(0, 12);
    asActor(
        userId,
        "CUSTOMER",
        () -> accountsService.placeHold(userId, new BigDecimal("40.00"), reference, "Hold"));

    AtomicInteger wins = new AtomicInteger();
    AtomicInteger rejections = new AtomicInteger();

    runConcurrent(
        2,
        i -> {
          try {
            asActor(
                userId,
                "CUSTOMER",
                () -> {
                  if (i == 0) {
                    accountsService.releaseHold(
                        userId, new BigDecimal("40.00"), reference, "Release race");
                  } else {
                    accountsService.captureHold(
                        userId, new BigDecimal("40.00"), reference, "Capture race");
                  }
                  return null;
                });
            wins.incrementAndGet();
          } catch (IllegalStateException _) {
            rejections.incrementAndGet();
          }
          return null;
        });

    assertThat(wins.get()).isEqualTo(1);
    assertThat(rejections.get()).isEqualTo(1);
    WalletSnapshot wallet = accountsService.getWallet(userId);
    assertThat(wallet.heldBalance()).isEqualByComparingTo("0.00");
    assertThat(wallet.availableBalance())
        .satisfiesAnyOf(
            bal -> assertThat(bal).isEqualByComparingTo("100.00"),
            bal -> assertThat(bal).isEqualByComparingTo("60.00"));
    verifier.verifyAll(List.of(userId));
  }

  @Test
  void doubleReleaseAndDoubleCaptureEachHaveExactlyOneEffect() throws Exception {
    UUID releaseUser = registerCustomerWithBalance(new BigDecimal("100.00"), "DBL-REL");
    String releaseRef = "DR-" + UUID.randomUUID().toString().substring(0, 12);
    asActor(
        releaseUser,
        "CUSTOMER",
        () -> accountsService.placeHold(releaseUser, new BigDecimal("35.00"), releaseRef, "Hold"));

    AtomicInteger releaseWins = new AtomicInteger();
    runConcurrent(
        10,
        i -> {
          try {
            asActor(
                releaseUser,
                "CUSTOMER",
                () ->
                    accountsService.releaseHold(
                        releaseUser, new BigDecimal("35.00"), releaseRef, "Double release"));
            releaseWins.incrementAndGet();
          } catch (IllegalStateException _) {
            // expected duplicate settlement rejection
          }
          return null;
        });
    assertThat(releaseWins.get()).isEqualTo(1);
    assertThat(accountsService.getWallet(releaseUser).availableBalance())
        .isEqualByComparingTo("100.00");
    assertThat(accountsService.getWallet(releaseUser).heldBalance()).isEqualByComparingTo("0.00");

    UUID captureUser = registerCustomerWithBalance(new BigDecimal("100.00"), "DBL-CAP");
    String captureRef = "DC-" + UUID.randomUUID().toString().substring(0, 12);
    asActor(
        captureUser,
        "CUSTOMER",
        () -> accountsService.placeHold(captureUser, new BigDecimal("35.00"), captureRef, "Hold"));

    AtomicInteger captureWins = new AtomicInteger();
    runConcurrent(
        10,
        i -> {
          try {
            asActor(
                captureUser,
                "CUSTOMER",
                () ->
                    accountsService.captureHold(
                        captureUser, new BigDecimal("35.00"), captureRef, "Double capture"));
            captureWins.incrementAndGet();
          } catch (IllegalStateException _) {
            // expected duplicate settlement rejection
          }
          return null;
        });
    assertThat(captureWins.get()).isEqualTo(1);
    assertThat(accountsService.getWallet(captureUser).availableBalance())
        .isEqualByComparingTo("65.00");
    assertThat(accountsService.getWallet(captureUser).heldBalance()).isEqualByComparingTo("0.00");

    verifier.verifyAll(List.of(releaseUser, captureUser));
  }

  @Test
  void concurrentTopUpsCreditDistinctReferencesAndDeduplicateSameReference() throws Exception {
    UUID userId = UUID.randomUUID();
    registerAccount(userId, AccountRole.CUSTOMER);

    runConcurrent(
        50,
        i ->
            asActor(
                userId,
                "CUSTOMER",
                () ->
                    accountsService.creditTopUp(
                        userId,
                        new BigDecimal("10.00"),
                        "CT-" + userId.toString().substring(0, 8) + "-" + i,
                        "Distinct top-up " + i)));

    WalletSnapshot afterDistinct = accountsService.getWallet(userId);
    assertThat(afterDistinct.availableBalance()).isEqualByComparingTo("500.00");
    Integer distinctEntries =
        jdbcTemplate.queryForObject(
            "SELECT count(*) FROM ledger_entries WHERE wallet_id = ? AND entry_type = 'TOP_UP'",
            Integer.class,
            afterDistinct.id());
    assertThat(distinctEntries).isEqualTo(50);

    String sameKey = "same-topup-key-" + userId;
    runConcurrent(
        10,
        i ->
            asActor(
                userId,
                "CUSTOMER",
                () ->
                    accountsService.topUp(
                        null, new BigDecimal("10.00"), TopUpMethod.CARD_SIMULATED, sameKey)));

    WalletSnapshot afterReplay = accountsService.getWallet(userId);
    assertThat(afterReplay.availableBalance()).isEqualByComparingTo("510.00");
    Integer totalEntries =
        jdbcTemplate.queryForObject(
            "SELECT count(*) FROM ledger_entries WHERE wallet_id = ? AND entry_type = 'TOP_UP'",
            Integer.class,
            afterReplay.id());
    assertThat(totalEntries).isEqualTo(51);

    verifier.verifyAll(List.of(userId));
  }

  @Test
  void mixedStormMaintainsAllLedgerInvariantsWithoutDeadlock() throws Exception {
    List<UUID> users = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      users.add(registerCustomerWithBalance(new BigDecimal("500.00"), "STORM-" + i));
    }

    int threads = 8;
    int opsPerThread = 38; // 304 randomized operations across 5 wallets
    SplittableRandom seedGen = new SplittableRandom(42L);
    long[] seeds = new long[threads];
    for (int t = 0; t < threads; t++) {
      seeds[t] = seedGen.nextLong();
    }

    runConcurrent(
        threads,
        threadIdx -> {
          SplittableRandom random = new SplittableRandom(seeds[threadIdx]);
          List<String> openHolds = new ArrayList<>();
          List<UUID> holdOwners = new ArrayList<>();
          List<BigDecimal> holdAmounts = new ArrayList<>();

          for (int step = 0; step < opsPerThread; step++) {
            int op = random.nextInt(4);
            UUID user = users.get(random.nextInt(users.size()));
            String ref =
                "ST-" + threadIdx + "-" + step + "-" + UUID.randomUUID().toString().substring(0, 6);
            try {
              if (op == 0) {
                BigDecimal amount = BigDecimal.valueOf(10 + random.nextInt(40)).setScale(2);
                asActor(
                    user,
                    "CUSTOMER",
                    () -> accountsService.creditTopUp(user, amount, ref, "Storm top-up"));
              } else if (op == 1) {
                BigDecimal amount = BigDecimal.valueOf(5 + random.nextInt(30)).setScale(2);
                boolean placed =
                    asActor(
                        user,
                        "CUSTOMER",
                        () -> accountsService.tryPlaceHold(user, amount, ref, "Storm hold"));
                if (placed) {
                  openHolds.add(ref);
                  holdOwners.add(user);
                  holdAmounts.add(amount);
                }
              } else if (!openHolds.isEmpty()) {
                int idx = random.nextInt(openHolds.size());
                String holdRef = openHolds.remove(idx);
                UUID owner = holdOwners.remove(idx);
                BigDecimal amt = holdAmounts.remove(idx);
                if (op == 2) {
                  asActor(
                      owner,
                      "CUSTOMER",
                      () -> accountsService.releaseHold(owner, amt, holdRef, "Storm release"));
                } else {
                  asActor(
                      owner,
                      "CUSTOMER",
                      () -> accountsService.captureHold(owner, amt, holdRef, "Storm capture"));
                }
              } else {
                BigDecimal amount = new BigDecimal("15.00");
                asActor(
                    user,
                    "CUSTOMER",
                    () -> accountsService.creditTopUp(user, amount, ref, "Storm fallback top-up"));
              }
            } catch (IllegalStateException | InsufficientFundsException _) {
              // expected under concurrent contention
            }
          }
          return null;
        });

    assertThat(users).hasSize(5);
    verifier.verifyAll(users);
  }

  @Test
  void agentCommissionAndCustomerHoldInOppositeOrderDoNotDeadlock() throws Exception {
    UUID agentId = UUID.randomUUID();
    UUID customerId = registerCustomerWithBalance(new BigDecimal("500.00"), "OPP-CUST");
    registerAccount(agentId, AccountRole.AGENT);
    asActor(
        agentId,
        "AGENT",
        () ->
            accountsService.creditTopUp(
                agentId,
                new BigDecimal("500.00"),
                "OPP-AGT-INIT-" + agentId.toString().substring(0, 6),
                "Agent initial"));

    runConcurrent(
        10,
        i -> {
          if (i % 2 == 0) {
            asActor(
                SYSTEM_ACTOR_ID,
                "ADMIN",
                () ->
                    accountsService.creditAgentCommission(
                        agentId,
                        new BigDecimal("2.00"),
                        "OPP-COM-" + i + "-" + UUID.randomUUID().toString().substring(0, 6),
                        "Commission " + i));
            asActor(
                customerId,
                "CUSTOMER",
                () ->
                    accountsService.placeHold(
                        customerId,
                        new BigDecimal("10.00"),
                        "OPP-CH-" + i + "-" + UUID.randomUUID().toString().substring(0, 6),
                        "Customer hold " + i));
          } else {
            asActor(
                customerId,
                "CUSTOMER",
                () ->
                    accountsService.placeHold(
                        customerId,
                        new BigDecimal("10.00"),
                        "OPP-CH2-" + i + "-" + UUID.randomUUID().toString().substring(0, 6),
                        "Customer hold " + i));
            asActor(
                agentId,
                "AGENT",
                () ->
                    accountsService.placeHold(
                        agentId,
                        new BigDecimal("10.00"),
                        "OPP-AH-" + i + "-" + UUID.randomUUID().toString().substring(0, 6),
                        "Agent hold " + i));
          }
          return null;
        });

    assertThat(accountsService.getWallet(agentId).availableBalance()).isNotNegative();
    verifier.verifyAll(List.of(agentId, customerId));
  }

  @Test
  void withdrawalEquivalentRejectsOverdraftAndOverCaptureWithNoPartialLedgerRow() {
    UUID userId = registerCustomerWithBalance(new BigDecimal("50.00"), "WITHDRAW");
    WalletSnapshot wallet = accountsService.getWallet(userId);

    assertThatThrownBy(
            () ->
                asActor(
                    userId,
                    "CUSTOMER",
                    () ->
                        accountsService.placeHold(
                            userId,
                            new BigDecimal("60.00"),
                            "WD-OVER-" + userId.toString().substring(0, 6),
                            "Exceeds available")))
        .isInstanceOf(InsufficientFundsException.class);

    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT count(*) FROM ledger_entries WHERE wallet_id = ?",
                Integer.class,
                wallet.id()))
        .isEqualTo(1);

    String holdRef = "WD-HOLD-" + userId.toString().substring(0, 6);
    asActor(
        userId,
        "CUSTOMER",
        () -> accountsService.placeHold(userId, new BigDecimal("30.00"), holdRef, "Valid hold"));

    assertThatThrownBy(
            () ->
                asActor(
                    userId,
                    "CUSTOMER",
                    () ->
                        accountsService.captureHold(
                            userId, new BigDecimal("35.00"), holdRef, "Over-capture")))
        .isInstanceOf(IllegalArgumentException.class);

    assertThat(
            jdbcTemplate.queryForObject(
                "SELECT count(*) FROM ledger_entries WHERE wallet_id = ? AND entry_type = 'CAPTURE'",
                Integer.class,
                wallet.id()))
        .isZero();

    WalletSnapshot after = accountsService.getWallet(userId);
    assertThat(after.availableBalance()).isEqualByComparingTo("20.00");
    assertThat(after.heldBalance()).isEqualByComparingTo("30.00");

    verifier.verifyAll(List.of(userId));
  }

  private UUID registerCustomerWithBalance(BigDecimal initialBalance, String tag) {
    UUID userId = UUID.randomUUID();
    registerAccount(userId, AccountRole.CUSTOMER);
    asActor(
        userId,
        "CUSTOMER",
        () ->
            accountsService.creditTopUp(
                userId,
                initialBalance,
                tag + "-INIT-" + userId.toString().substring(0, 6),
                "Initial balance"));
    return userId;
  }

  private void registerAccount(UUID userId, AccountRole role) {
    asActor(
        SYSTEM_ACTOR_ID,
        "ADMIN",
        () -> accountsService.registerAccount(userId, role, VerificationLevel.BASIC));
  }

  private <T> List<T> runConcurrent(int threadCount, IntTask<T> task) throws Exception {
    CountDownLatch ready = new CountDownLatch(threadCount);
    CountDownLatch start = new CountDownLatch(1);
    ExecutorService executor = Executors.newFixedThreadPool(threadCount);
    try {
      List<Future<T>> futures = new ArrayList<>();
      for (int i = 0; i < threadCount; i++) {
        final int idx = i;
        Callable<T> callable =
            () -> {
              ready.countDown();
              if (!start.await(FUTURE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting at start gate");
              }
              return task.run(idx);
            };
        futures.add(executor.submit(callable));
      }
      assertThat(ready.await(FUTURE_TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
      start.countDown();

      List<T> results = new ArrayList<>(threadCount);
      for (Future<T> future : futures) {
        try {
          results.add(future.get(FUTURE_TIMEOUT_SECONDS, TimeUnit.SECONDS));
        } catch (ExecutionException ex) {
          if (ex.getCause() instanceof RuntimeException runtime) {
            throw runtime;
          }
          throw new IllegalStateException(ex.getCause());
        }
      }
      return results;
    } finally {
      executor.shutdownNow();
    }
  }

  private <T> T asActor(UUID actorId, String role, java.util.function.Supplier<T> action) {
    SecurityContext previous = SecurityContextHolder.getContext();
    SecurityContext context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(
        new UsernamePasswordAuthenticationToken(
            actorId.toString(), "test", List.of(() -> "ROLE_" + role)));
    SecurityContextHolder.setContext(context);
    try {
      return action.get();
    } finally {
      SecurityContextHolder.setContext(previous);
    }
  }

  @FunctionalInterface
  private interface IntTask<T> {
    T run(int index) throws Exception;
  }
}
