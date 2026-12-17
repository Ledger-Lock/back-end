package tech.eyadsharkawy.ledgerlock.payment;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import tech.eyadsharkawy.ledgerlock.payment.domain.Payment;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentAmounts;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentRetryState;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStateTransition;
import tech.eyadsharkawy.ledgerlock.payment.domain.PaymentStatus;

@Entity
@Table(name = "payments")
class PaymentEntity {

  @Id private UUID id;

  @Column(name = "payment_reference", nullable = false, unique = true, length = 64)
  private String paymentReference;

  @Column(name = "idempotency_key", nullable = false, unique = true, length = 128)
  private String idempotencyKey;

  @Column(name = "payer_user_id")
  private UUID payerUserId;

  @Column(name = "initiated_by_user_id")
  private UUID initiatedByUserId;

  @Column(name = "service_id")
  private UUID serviceId;

  @Column(name = "customer_identifier", length = 128)
  private String customerIdentifier;

  @Column(name = "bill_amount", nullable = false, precision = 19, scale = 2)
  private BigDecimal billAmount;

  @Column(name = "service_fee", nullable = false, precision = 19, scale = 2)
  private BigDecimal serviceFee;

  @Column(name = "total_amount", nullable = false, precision = 19, scale = 2)
  private BigDecimal totalAmount;

  @Column(name = "agent_commission", nullable = false, precision = 19, scale = 2)
  private BigDecimal agentCommission;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 32)
  private PaymentStatus status;

  @Column(name = "biller_transaction_id", length = 128)
  private String billerTransactionId;

  @Column(name = "retry_count", nullable = false)
  private int retryCount;

  @Column(name = "next_retry_at")
  private Instant nextRetryAt;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Version private Long version;

  @OneToMany(
      mappedBy = "payment",
      cascade = {CascadeType.PERSIST, CascadeType.MERGE})
  @OrderBy("sequenceNumber ASC")
  private List<PaymentStateHistoryEntity> stateHistory = new ArrayList<>();

  protected PaymentEntity() {}

  static PaymentEntity from(Payment payment, Clock clock) {
    PaymentEntity entity = new PaymentEntity();
    entity.id = payment.id();
    entity.paymentReference = payment.paymentReference();
    entity.idempotencyKey = payment.idempotencyKey();
    entity.billAmount = payment.billAmount();
    entity.serviceFee = payment.serviceFee();
    entity.totalAmount = payment.totalAmount();
    entity.agentCommission = payment.agentCommission();
    entity.status = payment.status();
    entity.billerTransactionId = payment.billerTransactionId();
    entity.retryCount = payment.retryCount();
    entity.nextRetryAt = payment.nextRetryAt();
    Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
    entity.createdAt = now;
    entity.updatedAt = now;
    entity.appendNewTransitions(payment.stateHistory());
    return entity;
  }

  UUID id() {
    return id;
  }

  String paymentReference() {
    return paymentReference;
  }

  UUID payerUserId() {
    return payerUserId;
  }

  UUID initiatedByUserId() {
    return initiatedByUserId;
  }

  UUID serviceId() {
    return serviceId;
  }

  String customerIdentifier() {
    return customerIdentifier;
  }

  String billerTransactionId() {
    return billerTransactionId;
  }

  Instant createdAt() {
    return createdAt;
  }

  Instant updatedAt() {
    return updatedAt;
  }

  void assignExecutionMetadata(
      UUID payerUserId, UUID initiatedByUserId, UUID serviceId, String customerIdentifier) {
    this.payerUserId = payerUserId;
    this.initiatedByUserId = initiatedByUserId;
    this.serviceId = serviceId;
    this.customerIdentifier = customerIdentifier;
  }

  Long version() {
    return version;
  }

  Payment toDomain(Clock clock) {
    List<PaymentStateTransition> transitions =
        stateHistory.stream().map(PaymentStateHistoryEntity::toDomain).toList();
    Payment payment =
        Payment.restore(
            id,
            paymentReference,
            idempotencyKey,
            new PaymentAmounts(billAmount, serviceFee, agentCommission),
            new PaymentRetryState(retryCount, nextRetryAt),
            transitions,
            clock);
    if (billerTransactionId != null && !billerTransactionId.isBlank()) {
      payment.assignBillerTransactionId(billerTransactionId);
    }
    if (payment.status() != status) {
      throw new IllegalStateException(
          "Persisted payment status does not match its transition history");
    }
    return payment;
  }

  boolean matchesRequest(Payment candidate) {
    return idempotencyKey.equals(candidate.idempotencyKey())
        && billAmount.compareTo(candidate.billAmount()) == 0
        && serviceFee.compareTo(candidate.serviceFee()) == 0
        && agentCommission.compareTo(candidate.agentCommission()) == 0;
  }

  void updateFrom(Payment payment, Clock clock) {
    if (!id.equals(payment.id())
        || !paymentReference.equals(payment.paymentReference())
        || !idempotencyKey.equals(payment.idempotencyKey())) {
      throw new IllegalArgumentException("Payment identity cannot be changed");
    }
    status = payment.status();
    if (payment.billerTransactionId() != null) {
      billerTransactionId = payment.billerTransactionId();
    }
    retryCount = payment.retryCount();
    nextRetryAt = payment.nextRetryAt();
    updatedAt = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
    appendNewTransitions(payment.stateHistory());
  }

  private void appendNewTransitions(List<PaymentStateTransition> transitions) {
    if (transitions.size() < stateHistory.size()) {
      throw new IllegalArgumentException("Payment history cannot be shortened");
    }
    for (int index = 0; index < stateHistory.size(); index++) {
      if (!stateHistory.get(index).toDomain().equals(transitions.get(index))) {
        throw new IllegalArgumentException("Persisted payment history cannot be changed");
      }
    }
    for (int index = stateHistory.size(); index < transitions.size(); index++) {
      stateHistory.add(PaymentStateHistoryEntity.from(this, transitions.get(index), index + 1));
    }
  }
}
