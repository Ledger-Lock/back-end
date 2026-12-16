package tech.eyadsharkawy.ledgerlock.payment;

import java.util.UUID;

/** Published after a successful payment and its financial postings commit. */
public record PaymentCompletedEvent(String paymentReference, UUID payerUserId) {}
