package tech.eyadsharkawy.ledgerlock.payment;

import java.util.UUID;

/** Published after an explicit biller failure and release of the payment hold commit. */
public record PaymentFailedEvent(String paymentReference, UUID payerUserId) {}
