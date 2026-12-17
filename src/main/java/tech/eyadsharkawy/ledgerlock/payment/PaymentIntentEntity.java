package tech.eyadsharkawy.ledgerlock.payment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import tech.eyadsharkawy.ledgerlock.fees.ServiceCategory;

@Entity
@Immutable
@Table(name = "payment_intents")
class PaymentIntentEntity {

  @Id
  @Column(name = "payment_id")
  private UUID paymentId;

  @Column(name = "payer_user_id", nullable = false, updatable = false)
  private UUID payerUserId;

  @Column(name = "initiated_by_user_id", nullable = false, updatable = false)
  private UUID initiatedByUserId;

  @Column(name = "biller_code", nullable = false, updatable = false, length = 32)
  private String billerCode;

  @Enumerated(EnumType.STRING)
  @Column(name = "service_category", nullable = false, updatable = false, length = 32)
  private ServiceCategory serviceCategory;

  @Column(name = "customer_identifier", nullable = false, updatable = false, length = 128)
  private String customerIdentifier;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected PaymentIntentEntity() {}

  static PaymentIntentEntity create(PaymentRequest request, UUID paymentId, Instant now) {
    PaymentIntentEntity entity = new PaymentIntentEntity();
    entity.paymentId = paymentId;
    entity.payerUserId = request.payerUserId();
    entity.initiatedByUserId = request.initiatedByUserId();
    entity.billerCode = request.billerCode().trim().toUpperCase(java.util.Locale.ROOT);
    entity.serviceCategory = request.serviceCategory();
    entity.customerIdentifier = request.customerIdentifier();
    entity.createdAt = now;
    return entity;
  }

  UUID paymentId() {
    return paymentId;
  }

  UUID payerUserId() {
    return payerUserId;
  }

  UUID initiatedByUserId() {
    return initiatedByUserId;
  }

  String billerCode() {
    return billerCode;
  }

  ServiceCategory serviceCategory() {
    return serviceCategory;
  }

  String customerIdentifier() {
    return customerIdentifier;
  }

  Instant createdAt() {
    return createdAt;
  }

  boolean matches(PaymentRequest request) {
    return payerUserId.equals(request.payerUserId())
        && initiatedByUserId.equals(request.initiatedByUserId())
        && billerCode.equals(request.billerCode().trim().toUpperCase(java.util.Locale.ROOT))
        && serviceCategory == request.serviceCategory()
        && customerIdentifier.equals(request.customerIdentifier());
  }
}
