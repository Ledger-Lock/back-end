package tech.eyadsharkawy.ledgerlock.payment;

import java.util.UUID;

/** Published after a support-approved refund and compensating ledger movements commit. */
public record PaymentRefundedEvent(String paymentReference, UUID payerUserId) {}
