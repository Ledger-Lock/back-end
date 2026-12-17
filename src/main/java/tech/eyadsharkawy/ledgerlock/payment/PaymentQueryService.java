package tech.eyadsharkawy.ledgerlock.payment;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentView;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.ReconciliationPaymentRecord;

/** Read-only query facade exposing payment views and reconciliation projections across modules. */
public interface PaymentQueryService {

  /** Returns full payment details, transition history, and ledger postings by reference. */
  PaymentView getPaymentView(String paymentReference);

  /** Returns payments initiated for a biller within a half-open UTC time range. */
  List<ReconciliationPaymentRecord> findPaymentsForBillerInRange(
      String billerCode, Instant startInclusive, Instant endExclusive);

  /** Returns detached payment projections matching the supplied payment references. */
  List<ReconciliationPaymentRecord> findPaymentsByReferences(Collection<String> references);
}
