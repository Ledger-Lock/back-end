package tech.eyadsharkawy.ledgerlock.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import tech.eyadsharkawy.ledgerlock.fraud.FraudPolicyProvider;
import tech.eyadsharkawy.ledgerlock.fraud.FraudProperties;
import tech.eyadsharkawy.ledgerlock.payment.AdminDailyTotalsDtos.DailyTotalsResponse;
import tech.eyadsharkawy.ledgerlock.payment.PaymentRepository.DailyPaymentProjection;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;

class AdminDailyTotalsServiceTest {

  private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");
  private static final Instant NOW = Instant.parse("2026-12-18T12:00:00Z");
  private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  @Test
  void aggregatesDailyVolumesFeesCommissionsAndFailuresGroupedByBiller() {
    PaymentRepository repository = mock(PaymentRepository.class);
    FraudPolicyProvider fraudPolicyProvider =
        () ->
            new FraudProperties(
                new BigDecimal("5.00"),
                new BigDecimal("10000.00"),
                new BigDecimal("5000.00"),
                new BigDecimal("30000.00"),
                5,
                Duration.ofSeconds(60),
                Duration.ofMinutes(10),
                CAIRO);

    LocalDate targetDate = LocalDate.of(2026, 12, 18);
    Instant startInclusive = targetDate.atStartOfDay(CAIRO).toInstant();
    Instant endExclusive = targetDate.plusDays(1).atStartOfDay(CAIRO).toInstant();

    when(repository.findDailyPaymentProjections(startInclusive, endExclusive))
        .thenReturn(
            List.of(
                row("ELECTROCO", PaymentStatus.COMPLETED, "100.00", "2.50", "1.00"),
                row("ELECTROCO", PaymentStatus.FAILED, "200.00", "2.50", "0.00"),
                row("AQUACO", PaymentStatus.COMPLETED, "50.00", "2.50", "0.00"),
                row("AQUACO", PaymentStatus.REJECTED, "10.00", "2.50", "0.00"),
                row("TOPUPNET", PaymentStatus.REFUNDED, "30.00", "1.00", "0.00")));

    AdminDailyTotalsService service =
        new AdminDailyTotalsService(repository, fraudPolicyProvider, FIXED_CLOCK);

    DailyTotalsResponse response = service.getDailyTotals(targetDate);

    assertEquals(targetDate, response.date());
    assertEquals(5, response.totalPaymentsCount());
    assertEquals(2, response.completedPaymentsCount());
    assertEquals(2, response.failedPaymentsCount());
    assertEquals(new BigDecimal("150.00"), response.totalPaymentVolume());
    assertEquals(new BigDecimal("5.00"), response.totalFeesEarned());
    assertEquals(new BigDecimal("1.00"), response.totalAgentCommissionsPaid());

    assertEquals(3, response.billers().size());
    assertEquals("AQUACO", response.billers().get(0).billerCode());
    assertEquals(1, response.billers().get(0).completedCount());
    assertEquals(1, response.billers().get(0).failedCount());
    assertEquals(new BigDecimal("50.00"), response.billers().get(0).totalVolume());

    assertEquals("ELECTROCO", response.billers().get(1).billerCode());
    assertEquals(1, response.billers().get(1).completedCount());
    assertEquals(1, response.billers().get(1).failedCount());
    assertEquals(new BigDecimal("100.00"), response.billers().get(1).totalVolume());
    assertEquals(new BigDecimal("2.50"), response.billers().get(1).totalFeesEarned());
    assertEquals(new BigDecimal("1.00"), response.billers().get(1).totalAgentCommissionsPaid());
  }

  private static DailyPaymentProjection row(
      String billerCode,
      PaymentStatus status,
      String billAmount,
      String serviceFee,
      String agentCommission) {
    return new DailyPaymentProjection(
        billerCode,
        status,
        new BigDecimal(billAmount),
        new BigDecimal(serviceFee),
        new BigDecimal(agentCommission));
  }
}
