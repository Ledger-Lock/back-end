package tech.eyadsharkawy.ledgerlock.payment;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;
import tech.eyadsharkawy.ledgerlock.fees.ServiceCategory;

/** Validated input for a customer or retail-agent initiated bill payment. */
public record PaymentRequest(
    String paymentReference,
    String idempotencyKey,
    UUID payerUserId,
    UUID initiatedByUserId,
    String billerCode,
    ServiceCategory serviceCategory,
    BigDecimal billAmount,
    String customerIdentifier) {

  /** Validates required payment identity and amount fields. */
  public PaymentRequest {
    requireText(paymentReference, "paymentReference");
    requireText(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(payerUserId, "payerUserId must not be null");
    Objects.requireNonNull(initiatedByUserId, "initiatedByUserId must not be null");
    requireText(billerCode, "billerCode");
    Objects.requireNonNull(serviceCategory, "serviceCategory must not be null");
    Objects.requireNonNull(billAmount, "billAmount must not be null");
    requireText(customerIdentifier, "customerIdentifier");
  }

  private static void requireText(String value, String name) {
    Objects.requireNonNull(value, name + " must not be null");
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
  }
}
