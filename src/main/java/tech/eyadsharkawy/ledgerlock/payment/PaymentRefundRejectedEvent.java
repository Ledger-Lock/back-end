package tech.eyadsharkawy.ledgerlock.payment;

import java.util.UUID;

/** Published after support rejects a refund request and the payment returns to COMPLETED. */
public record PaymentRefundRejectedEvent(
    String paymentReference, UUID payerUserId, String reason) {}
