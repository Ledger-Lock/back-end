package tech.eyadsharkawy.ledgerlock.payment;

import jakarta.persistence.LockModeType;
import java.time.Clock;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tech.eyadsharkawy.ledgerlock.payment.domain.Payment;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;

interface PaymentRepository extends JpaRepository<PaymentEntity, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select payment from PaymentEntity payment where payment.id = :paymentId")
  Optional<PaymentEntity> findByIdForUpdate(@Param("paymentId") UUID paymentId);

  default Payment saveNew(Payment payment, Clock clock) {
    return save(PaymentEntity.from(payment)).toDomain(clock);
  }

  default Payment transition(
      UUID paymentId, PaymentStatus targetStatus, String reason, Clock clock) {
    PaymentEntity entity =
        findByIdForUpdate(paymentId)
            .orElseThrow(() -> new NoSuchElementException("Payment not found: " + paymentId));
    Payment payment = entity.toDomain(clock);
    payment.transitionTo(targetStatus, reason);
    entity.updateFrom(payment);
    return save(entity).toDomain(clock);
  }

  default Payment find(UUID paymentId, Clock clock) {
    PaymentEntity entity =
        findById(paymentId)
            .orElseThrow(() -> new NoSuchElementException("Payment not found: " + paymentId));
    return entity.toDomain(clock);
  }
}
