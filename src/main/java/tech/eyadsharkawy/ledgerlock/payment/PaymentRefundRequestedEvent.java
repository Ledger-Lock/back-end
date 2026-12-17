package tech.eyadsharkawy.ledgerlock.payment;

import java.util.UUID;

/** Published after a payer's refund request and state transition commit. */
public record PaymentRefundRequestedEvent(
    String paymentReference, UUID payerUserId, String reason) {}
