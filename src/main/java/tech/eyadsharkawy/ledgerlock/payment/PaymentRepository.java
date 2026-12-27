package tech.eyadsharkawy.ledgerlock.payment;

import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tech.eyadsharkawy.ledgerlock.payment.PaymentDtos.PaymentSummary;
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

  @Query(
      """
      select new tech.eyadsharkawy.ledgerlock.payment.PaymentRepository$DailyPaymentProjection(
          intent.billerCode,
          payment.status,
          payment.billAmount,
          payment.serviceFee,
          payment.agentCommission)
      from PaymentEntity payment, PaymentIntentEntity intent
      where intent.paymentId = payment.id
        and payment.createdAt >= :startInclusive
        and payment.createdAt < :endExclusive
      """)
  List<DailyPaymentProjection> findDailyPaymentProjections(
      @Param("startInclusive") Instant startInclusive, @Param("endExclusive") Instant endExclusive);

  record DailyPaymentProjection(
      String billerCode,
      PaymentStatus status,
      BigDecimal billAmount,
      BigDecimal serviceFee,
      BigDecimal agentCommission) {}

  @Query(
      value =
          """
          select new tech.eyadsharkawy.ledgerlock.payment.PaymentDtos$PaymentSummary(
              payment.id,
              payment.paymentReference,
              intent.payerUserId,
              intent.initiatedByUserId,
              intent.billerCode,
              intent.serviceCategory,
              intent.customerIdentifier,
              payment.billAmount,
              payment.serviceFee,
              payment.totalAmount,
              payment.status,
              payment.createdAt,
              payment.updatedAt)
          from PaymentEntity payment, PaymentIntentEntity intent
          where intent.paymentId = payment.id
            and (:actorId is null
                 or intent.payerUserId = :actorId
                 or intent.initiatedByUserId = :actorId)
            and (:status is null or payment.status = :status)
            and (:billerCode = '' or upper(intent.billerCode) = :billerCode)
            and (
              :query = ''
              or lower(payment.paymentReference) like lower(concat('%', :query, '%'))
              or lower(coalesce(intent.customerIdentifier, '')) like lower(concat('%', :query, '%'))
              or lower(intent.billerCode) like lower(concat('%', :query, '%'))
              or lower(cast(intent.serviceCategory as string)) like lower(concat('%', :query, '%'))
              or lower(coalesce(payment.billerTransactionId, '')) like lower(concat('%', :query, '%'))
              or (:hasMatchingPayers = true and intent.payerUserId in :matchingPayerIds)
            )
          order by payment.createdAt desc, payment.id asc
          """,
      countQuery =
          """
          select count(payment)
          from PaymentEntity payment, PaymentIntentEntity intent
          where intent.paymentId = payment.id
            and (:actorId is null
                 or intent.payerUserId = :actorId
                 or intent.initiatedByUserId = :actorId)
            and (:status is null or payment.status = :status)
            and (:billerCode = '' or upper(intent.billerCode) = :billerCode)
            and (
              :query = ''
              or lower(payment.paymentReference) like lower(concat('%', :query, '%'))
              or lower(coalesce(intent.customerIdentifier, '')) like lower(concat('%', :query, '%'))
              or lower(intent.billerCode) like lower(concat('%', :query, '%'))
              or lower(cast(intent.serviceCategory as string)) like lower(concat('%', :query, '%'))
              or lower(coalesce(payment.billerTransactionId, '')) like lower(concat('%', :query, '%'))
              or (:hasMatchingPayers = true and intent.payerUserId in :matchingPayerIds)
            )
          """)
  Page<PaymentSummary> searchPayments(
      @Param("actorId") UUID actorId,
      @Param("status") PaymentStatus status,
      @Param("billerCode") String billerCode,
      @Param("query") String query,
      @Param("hasMatchingPayers") boolean hasMatchingPayers,
      @Param("matchingPayerIds") Collection<UUID> matchingPayerIds,
      Pageable pageable);
}
