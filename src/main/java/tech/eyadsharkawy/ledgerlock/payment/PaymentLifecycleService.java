package tech.eyadsharkawy.ledgerlock.payment;

import java.time.Clock;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.eyadsharkawy.ledgerlock.payment.domain.Payment;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;

/** Application service for creating payments and enforcing persisted lifecycle transitions. */
@Service
public class PaymentLifecycleService {

  private final PaymentRepository paymentRepository;
  private final Clock clock;

  PaymentLifecycleService(PaymentRepository paymentRepository) {
    this.paymentRepository = paymentRepository;
    this.clock = Clock.systemUTC();
  }

  /** Creates and persists a payment in the initial {@link PaymentStatus#INITIATED} state. */
  @Transactional
  public Payment createPayment(String paymentReference) {
    Payment payment = new Payment(UUID.randomUUID(), paymentReference, clock);
    return paymentRepository.saveNew(payment, clock);
  }

  /** Applies and persists one valid lifecycle transition. */
  @Transactional
  public Payment transitionPayment(UUID paymentId, PaymentStatus targetStatus, String reason) {
    PaymentEntity entity =
        paymentRepository
            .findByIdForUpdate(paymentId)
            .orElseThrow(() -> new NoSuchElementException("Payment not found: " + paymentId));
    Payment payment = entity.toDomain(clock);
    payment.transitionTo(targetStatus, reason);
    entity.updateFrom(payment);
    return paymentRepository.save(entity).toDomain(clock);
  }

  /** Returns a payment and its complete persisted transition history. */
  @Transactional(readOnly = true)
  public Payment getPayment(UUID paymentId) {
    return paymentRepository.find(paymentId, clock);
  }
}
