package tech.eyadsharkawy.ledgerlock.notifications;

import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/** Consumes committed payment lifecycle messages from Kafka and triggers notifications. */
@Component
@ConditionalOnProperty(
    name = "ledgerlock.kafka.enabled",
    havingValue = "true",
    matchIfMissing = true)
class PaymentNotificationConsumer {

  private static final Logger log = LoggerFactory.getLogger(PaymentNotificationConsumer.class);
  private static final String MDC_PAYMENT_REFERENCE = "paymentReference";

  private final NotificationService notificationService;
  private final ObjectMapper mapper;

  PaymentNotificationConsumer(NotificationService notificationService, ObjectMapper mapper) {
    this.notificationService = notificationService;
    this.mapper = mapper;
  }

  @KafkaListener(
      topics = {
        "${ledgerlock.kafka.topics.completed}",
        "${ledgerlock.kafka.topics.failed}",
        "${ledgerlock.kafka.topics.refunded}",
        "${ledgerlock.kafka.topics.refund-lifecycle}"
      },
      groupId = "${spring.kafka.consumer.group-id:ledgerlock-notifications}")
  public void onPaymentEvent(String rawPayload) {
    IncomingPaymentEvent event;
    try {
      event = mapper.readValue(rawPayload, IncomingPaymentEvent.class);
    } catch (JacksonException ex) {
      log.error("Failed to deserialize payment Kafka event payload", ex);
      return;
    }
    String previousRef = MDC.get(MDC_PAYMENT_REFERENCE);
    MDC.put(MDC_PAYMENT_REFERENCE, event.paymentReference());
    try {
      notificationService.handlePaymentEvent(
          event.payerUserId(), event.paymentReference(), event.eventType(), formatMessage(event));
    } finally {
      if (previousRef == null) {
        MDC.remove(MDC_PAYMENT_REFERENCE);
      } else {
        MDC.put(MDC_PAYMENT_REFERENCE, previousRef);
      }
    }
  }

  private static String formatMessage(IncomingPaymentEvent event) {
    String ref = event.paymentReference();
    String reason = event.reason() == null ? "" : event.reason();
    return switch (event.eventType()) {
      case "PAYMENT_COMPLETED" -> "Payment " + ref + " completed";
      case "PAYMENT_FAILED" -> "Payment " + ref + " failed: " + reason;
      case "PAYMENT_REFUNDED" -> "Payment " + ref + " refunded: " + reason;
      case "PAYMENT_REFUND_REQUESTED" -> "Refund requested for " + ref + ": " + reason;
      case "PAYMENT_REFUND_REJECTED" -> "Refund rejected for " + ref + ": " + reason;
      default -> "Payment " + ref + " event " + event.eventType() + ": " + reason;
    };
  }

  private record IncomingPaymentEvent(
      String eventType,
      String paymentReference,
      UUID payerUserId,
      String reason,
      Instant occurredAt) {}
}
