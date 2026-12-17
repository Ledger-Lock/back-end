package tech.eyadsharkawy.ledgerlock.payment;

import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Publishes committed payment lifecycle domain events to Apache Kafka without ever failing or
 * rolling back settled transactions on broker errors.
 */
@Component
@ConditionalOnProperty(
    name = "ledgerlock.kafka.enabled",
    havingValue = "true",
    matchIfMissing = true)
class PaymentKafkaEventPublisher {

  private static final Logger log = LoggerFactory.getLogger(PaymentKafkaEventPublisher.class);

  private final KafkaTemplate<String, String> kafkaTemplate;
  private final PaymentKafkaProperties properties;
  private final ObjectMapper mapper;
  private final Clock clock;

  PaymentKafkaEventPublisher(
      KafkaTemplate<String, String> kafkaTemplate,
      PaymentKafkaProperties properties,
      ObjectMapper mapper,
      Clock clock) {
    this.kafkaTemplate = kafkaTemplate;
    this.properties = properties;
    this.mapper = mapper;
    this.clock = clock;
  }

  @EventListener
  public void onCompleted(PaymentCompletedEvent event) {
    send(
        properties.topics().completed(),
        new PaymentEventMessage(
            "PAYMENT_COMPLETED",
            event.paymentReference(),
            event.payerUserId(),
            "Payment settled",
            Instant.now(clock)));
  }

  @EventListener
  public void onFailed(PaymentFailedEvent event) {
    send(
        properties.topics().failed(),
        new PaymentEventMessage(
            "PAYMENT_FAILED",
            event.paymentReference(),
            event.payerUserId(),
            "Payment failed and hold released",
            Instant.now(clock)));
  }

  @EventListener
  public void onRefunded(PaymentRefundedEvent event) {
    send(
        properties.topics().refunded(),
        new PaymentEventMessage(
            "PAYMENT_REFUNDED",
            event.paymentReference(),
            event.payerUserId(),
            "Post-completion refund approved",
            Instant.now(clock)));
  }

  @EventListener
  public void onRefundRequested(PaymentRefundRequestedEvent event) {
    send(
        properties.topics().refundLifecycle(),
        new PaymentEventMessage(
            "PAYMENT_REFUND_REQUESTED",
            event.paymentReference(),
            event.payerUserId(),
            event.reason(),
            Instant.now(clock)));
  }

  @EventListener
  public void onRefundRejected(PaymentRefundRejectedEvent event) {
    send(
        properties.topics().refundLifecycle(),
        new PaymentEventMessage(
            "PAYMENT_REFUND_REJECTED",
            event.paymentReference(),
            event.payerUserId(),
            event.reason(),
            Instant.now(clock)));
  }

  private void send(String topic, PaymentEventMessage message) {
    try {
      String payload = mapper.writeValueAsString(message);
      kafkaTemplate
          .send(topic, message.paymentReference(), payload)
          .whenComplete(
              (result, ex) -> {
                if (ex != null) {
                  log.error(
                      "Failed to publish {} for payment {} to Kafka topic {}",
                      message.eventType(),
                      message.paymentReference(),
                      topic,
                      ex);
                }
              });
    } catch (RuntimeException ex) {
      log.error(
          "Error dispatching {} for payment {} to Kafka topic {}",
          message.eventType(),
          message.paymentReference(),
          topic,
          ex);
    }
  }
}
