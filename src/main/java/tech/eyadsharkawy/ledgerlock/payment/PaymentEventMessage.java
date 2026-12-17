package tech.eyadsharkawy.ledgerlock.payment;

import java.time.Instant;
import java.util.UUID;

/** JSON message payload published to Kafka after a payment lifecycle transaction commits. */
public record PaymentEventMessage(
    String eventType,
    String paymentReference,
    UUID payerUserId,
    String reason,
    Instant occurredAt) {}
