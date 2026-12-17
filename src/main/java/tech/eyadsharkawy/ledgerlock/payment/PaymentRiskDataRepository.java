package tech.eyadsharkawy.ledgerlock.payment;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class PaymentRiskDataRepository {

  private static final String DAILY_TOTAL_SQL =
      "select coalesce(sum(bill_amount), 0) from payments "
          + "where payer_user_id = ? and created_at >= ? and created_at < ? "
          + "and status in ('FUNDS_HELD', 'SENT_TO_BILLER', 'UNKNOWN', 'COMPLETED', "
          + "'REFUND_REQUESTED')";

  private static final String RECENT_ATTEMPTS_SQL =
      "select count(*) from payments where initiated_by_user_id = ? and created_at >= ?";

  private final JdbcTemplate jdbcTemplate;

  PaymentRiskDataRepository(JdbcTemplate jdbcTemplate) {
    this.jdbcTemplate = jdbcTemplate;
  }

  BigDecimal dailyPrincipalTotal(UUID payerUserId, Instant startOfDay, Instant startOfNextDay) {
    BigDecimal amount =
        jdbcTemplate.queryForObject(
            DAILY_TOTAL_SQL,
            BigDecimal.class,
            payerUserId,
            Timestamp.from(startOfDay),
            Timestamp.from(startOfNextDay));
    return amount == null ? BigDecimal.ZERO.setScale(2) : amount;
  }

  int recentAttemptCount(UUID initiatorUserId, Instant since) {
    Integer count =
        jdbcTemplate.queryForObject(
            RECENT_ATTEMPTS_SQL, Integer.class, initiatorUserId, Timestamp.from(since));
    return count == null ? 0 : count;
  }
}
