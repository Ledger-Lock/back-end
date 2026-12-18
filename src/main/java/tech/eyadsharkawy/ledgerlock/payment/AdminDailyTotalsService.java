package tech.eyadsharkawy.ledgerlock.payment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.eyadsharkawy.ledgerlock.fraud.FraudPolicyProvider;
import tech.eyadsharkawy.ledgerlock.payment.AdminDailyTotalsDtos.BillerDailyTotal;
import tech.eyadsharkawy.ledgerlock.payment.AdminDailyTotalsDtos.DailyTotalsResponse;
import tech.eyadsharkawy.ledgerlock.payment.PaymentRepository.DailyPaymentProjection;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;

@Service
class AdminDailyTotalsService {

  private static final BigDecimal ZERO_EGP = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

  private final PaymentRepository paymentRepository;
  private final FraudPolicyProvider fraudPolicyProvider;
  private final Clock clock;

  AdminDailyTotalsService(
      PaymentRepository paymentRepository, FraudPolicyProvider fraudPolicyProvider, Clock clock) {
    this.paymentRepository = paymentRepository;
    this.fraudPolicyProvider = fraudPolicyProvider;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  DailyTotalsResponse getDailyTotals(LocalDate targetDate) {
    ZoneId zone = fraudPolicyProvider.currentPolicy().accountingZone();
    LocalDate effectiveDate = targetDate != null ? targetDate : LocalDate.now(clock.withZone(zone));
    Instant startInclusive = effectiveDate.atStartOfDay(zone).toInstant();
    Instant endExclusive = effectiveDate.plusDays(1).atStartOfDay(zone).toInstant();

    List<DailyPaymentProjection> rows =
        paymentRepository.findDailyPaymentProjections(startInclusive, endExclusive);

    Map<String, BillerAccumulator> byBiller = new TreeMap<>();
    BillerAccumulator overall = new BillerAccumulator();

    for (DailyPaymentProjection row : rows) {
      String billerCode = row.billerCode() == null ? "UNKNOWN" : row.billerCode();
      BillerAccumulator billerAcc =
          byBiller.computeIfAbsent(billerCode, k -> new BillerAccumulator());
      billerAcc.add(row);
      overall.add(row);
    }

    List<BillerDailyTotal> billerTotals =
        byBiller.entrySet().stream()
            .map(entry -> entry.getValue().toBillerTotal(entry.getKey()))
            .toList();

    return new DailyTotalsResponse(
        effectiveDate,
        overall.totalCount,
        overall.completedCount,
        overall.failedCount,
        overall.totalVolume.setScale(2, RoundingMode.HALF_UP),
        overall.totalFeesEarned.setScale(2, RoundingMode.HALF_UP),
        overall.totalAgentCommissionsPaid.setScale(2, RoundingMode.HALF_UP),
        billerTotals);
  }

  private static final class BillerAccumulator {
    private long totalCount;
    private long completedCount;
    private long failedCount;
    private BigDecimal totalVolume = ZERO_EGP;
    private BigDecimal totalFeesEarned = ZERO_EGP;
    private BigDecimal totalAgentCommissionsPaid = ZERO_EGP;

    void add(DailyPaymentProjection row) {
      totalCount++;
      PaymentStatus status = row.status();
      if (status == PaymentStatus.COMPLETED || status == PaymentStatus.REFUND_REQUESTED) {
        completedCount++;
        totalVolume = totalVolume.add(nonNull(row.billAmount()));
        totalFeesEarned = totalFeesEarned.add(nonNull(row.serviceFee()));
        totalAgentCommissionsPaid = totalAgentCommissionsPaid.add(nonNull(row.agentCommission()));
      } else if (status == PaymentStatus.FAILED || status == PaymentStatus.REJECTED) {
        failedCount++;
      }
    }

    BillerDailyTotal toBillerTotal(String billerCode) {
      return new BillerDailyTotal(
          billerCode,
          totalCount,
          completedCount,
          failedCount,
          totalVolume.setScale(2, RoundingMode.HALF_UP),
          totalFeesEarned.setScale(2, RoundingMode.HALF_UP),
          totalAgentCommissionsPaid.setScale(2, RoundingMode.HALF_UP));
    }

    private static BigDecimal nonNull(BigDecimal value) {
      return value == null ? ZERO_EGP : value;
    }
  }
}
