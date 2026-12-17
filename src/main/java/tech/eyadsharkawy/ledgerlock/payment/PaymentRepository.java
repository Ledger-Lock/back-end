package tech.eyadsharkawy.ledgerlock.payment;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;

interface PaymentRepository extends JpaRepository<PaymentEntity, UUID> {

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select payment from PaymentEntity payment where payment.id = :paymentId")
  Optional<PaymentEntity> findByIdForUpdate(@Param("paymentId") UUID paymentId);

  Optional<PaymentEntity> findByIdempotencyKey(String idempotencyKey);

  @Query(
      value = "select 1 from pg_advisory_xact_lock(hashtextextended(:idempotencyKey, 0))",
      nativeQuery = true)
  Integer lockIdempotencyKey(@Param("idempotencyKey") String idempotencyKey);

  Optional<PaymentEntity> findByPaymentReference(String paymentReference);

  List<PaymentEntity>
      findByStatusAndNextRetryAtLessThanEqualAndRetryCountLessThanOrderByNextRetryAtAsc(
          PaymentStatus status, Instant now, int maxRetries);

  List<PaymentEntity> findByPaymentReferenceIn(Collection<String> references);

  @Query(
      """
      select payment from PaymentEntity payment, PaymentIntentEntity intent
      where intent.paymentId = payment.id
        and intent.billerCode = :billerCode
        and payment.createdAt >= :startInclusive
        and payment.createdAt < :endExclusive
      order by payment.createdAt asc
      """)
  List<PaymentEntity> findByBillerCodeAndCreatedAtBetween(
      @Param("billerCode") String billerCode,
      @Param("startInclusive") Instant startInclusive,
      @Param("endExclusive") Instant endExclusive);
}
