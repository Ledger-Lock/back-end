package tech.eyadsharkawy.ledgerlock.fraud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tech.eyadsharkawy.ledgerlock.accounts.domain.VerificationLevel;

class FraudCheckChainTest {

  private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
  private static final FraudProperties PROPERTIES =
      new FraudProperties(
          new BigDecimal("5.00"),
          new BigDecimal("10000.00"),
          new BigDecimal("5000.00"),
          new BigDecimal("30000.00"),
          5,
          Duration.ofSeconds(60),
          Duration.ofMinutes(10),
          ZoneId.of("Africa/Cairo"));

  @Test
  void acceptsPrincipalAtSingleAndDailyLimitBoundaries() {
    FraudCheckChain chain = chain();

    Optional<FraudRejection> result =
        chain.evaluate(context(new BigDecimal("200.00"), new BigDecimal("4800.00"), 0));

    assertTrue(result.isEmpty());
  }

  @Test
  void rejectsDailyLimitExceededBeforeWalletHold() {
    Optional<FraudRejection> result =
        chain().evaluate(context(new BigDecimal("201.00"), new BigDecimal("4800.00"), 0));

    assertEquals(
        Optional.of(FraudRejectionCode.DAILY_LIMIT_EXCEEDED), result.map(FraudRejection::code));
  }

  @Test
  void appliesVerifiedDailyLimit() {
    FraudCheckChain chain = chain();
    PaymentRiskContext context =
        new PaymentRiskContext(
            UUID.randomUUID(),
            new BigDecimal("1000.00"),
            new BigDecimal("29000.00"),
            0,
            VerificationLevel.VERIFIED,
            true,
            false,
            null,
            NOW);

    assertTrue(chain.evaluate(context).isEmpty());
  }

  @Test
  void rejectsBelowMinimumAndAboveMaximumSinglePayment() {
    FraudCheckChain chain = chain();

    assertEquals(
        Optional.of(FraudRejectionCode.SINGLE_LIMIT_EXCEEDED),
        chain
            .evaluate(context(new BigDecimal("4.99"), BigDecimal.ZERO, 0))
            .map(FraudRejection::code));
    assertEquals(
        Optional.of(FraudRejectionCode.SINGLE_LIMIT_EXCEEDED),
        chain
            .evaluate(context(new BigDecimal("10000.01"), BigDecimal.ZERO, 0))
            .map(FraudRejection::code));
  }

  @Test
  void rejectsSixthAttemptAndKeepsExistingBlockUntilExpiry() {
    FraudCheckChain chain = chain();

    assertEquals(
        Optional.of(FraudRejectionCode.VELOCITY_LIMIT_EXCEEDED),
        chain.evaluate(context(BigDecimal.TEN, BigDecimal.ZERO, 5)).map(FraudRejection::code));
    PaymentRiskContext blocked =
        new PaymentRiskContext(
            UUID.randomUUID(),
            BigDecimal.TEN,
            BigDecimal.ZERO,
            0,
            VerificationLevel.BASIC,
            true,
            false,
            NOW.plusSeconds(1),
            NOW);
    assertEquals(
        Optional.of(FraudRejectionCode.ACCOUNT_TEMPORARILY_BLOCKED),
        chain.evaluate(blocked).map(FraudRejection::code));
  }

  @Test
  void rejectsInactiveAndManuallyBlockedAccounts() {
    FraudCheckChain chain = chain();

    assertEquals(
        Optional.of(FraudRejectionCode.ACCOUNT_INACTIVE),
        chain
            .evaluate(context(BigDecimal.TEN, BigDecimal.ZERO, 0, false, false))
            .map(FraudRejection::code));
    assertEquals(
        Optional.of(FraudRejectionCode.ACCOUNT_MANUALLY_BLOCKED),
        chain
            .evaluate(context(BigDecimal.TEN, BigDecimal.ZERO, 0, true, true))
            .map(FraudRejection::code));
  }

  private static FraudCheckChain chain() {
    return new FraudCheckChain(
        List.of(
            new AccountStatusRule(),
            new VelocityAbuseRule(PROPERTIES),
            new SingleTransactionLimitRule(PROPERTIES),
            new DailyPaymentLimitRule(PROPERTIES)));
  }

  private static PaymentRiskContext context(BigDecimal bill, BigDecimal priorDaily, int attempts) {
    return context(bill, priorDaily, attempts, true, false);
  }

  private static PaymentRiskContext context(
      BigDecimal bill,
      BigDecimal priorDaily,
      int attempts,
      boolean active,
      boolean manuallyBlocked) {
    return new PaymentRiskContext(
        UUID.randomUUID(),
        bill,
        priorDaily,
        attempts,
        VerificationLevel.BASIC,
        active,
        manuallyBlocked,
        null,
        NOW);
  }
}
