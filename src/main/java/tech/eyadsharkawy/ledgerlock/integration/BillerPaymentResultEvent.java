package tech.eyadsharkawy.ledgerlock.integration;

import tech.eyadsharkawy.ledgerlock.integration.BillerContract.BillerPaymentStatus;

/** Domain event published when an async callback or batch result file finalizes a payment. */
public record BillerPaymentResultEvent(
    String reference,
    String billerCode,
    BillerPaymentStatus status,
    String billerReference,
    String errorCode,
    String message,
    String source) {}
