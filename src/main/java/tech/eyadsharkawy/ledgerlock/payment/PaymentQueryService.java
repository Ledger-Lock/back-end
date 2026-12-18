package tech.eyadsharkawy.ledgerlock.payment;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentSummary;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentView;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.ReconciliationPaymentRecord;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;

/** Read-only query facade exposing payment views and reconciliation projections across modules. */
public interface PaymentQueryService {

  /** Returns full payment details, transition history, and ledger postings by reference. */
  PaymentView getPaymentView(String paymentReference);

  /** Returns a paginated list of payments filtered by optional actor scope, status, and biller. */
  default Page<PaymentSummary> searchPayments(
      UUID actorId, PaymentStatus status, String billerCode, Pageable pageable) {
    return searchPayments(actorId, status, billerCode, null, pageable);
  }

  /** Returns a paginated list of payments filtered by actor, status, biller, and text query. */
  Page<PaymentSummary> searchPayments(
      UUID actorId, PaymentStatus status, String billerCode, String query, Pageable pageable);

  /** Returns payments initiated for a biller within a half-open UTC time range. */
  List<ReconciliationPaymentRecord> findPaymentsForBillerInRange(
      String billerCode, Instant startInclusive, Instant endExclusive);

  /** Returns detached payment projections matching the supplied payment references. */
  List<ReconciliationPaymentRecord> findPaymentsByReferences(Collection<String> references);
}
