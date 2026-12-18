package tech.eyadsharkawy.ledgerlock.payment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** DTOs for the admin daily financial totals dashboard. */
public final class AdminDailyTotalsDtos {

  private AdminDailyTotalsDtos() {}

  /** Daily aggregated payment counts, volumes, fees, commissions, and per-biller breakdown. */
  public record DailyTotalsResponse(
      LocalDate date,
      long totalPaymentsCount,
      long completedPaymentsCount,
      long failedPaymentsCount,
      BigDecimal totalPaymentVolume,
      BigDecimal totalFeesEarned,
      BigDecimal totalAgentCommissionsPaid,
      List<BillerDailyTotal> billers) {}

  /** Aggregated daily totals for a single biller. */
  public record BillerDailyTotal(
      String billerCode,
      long totalCount,
      long completedCount,
      long failedCount,
      BigDecimal totalVolume,
      BigDecimal totalFeesEarned,
      BigDecimal totalAgentCommissionsPaid) {}
}
