package tech.eyadsharkawy.ledgerlock.payment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class PaymentKafkaEventPublisherTest {

  private static final Instant NOW = Instant.parse("2026-12-17T14:00:00Z");
  private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  @Test
  @SuppressWarnings("unchecked")
  void publishesPaymentEventsToConfiguredKafkaTopicsAndSwallowsBrokerFailures() {
    KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
    when(kafkaTemplate.send(anyString(), anyString(), anyString()))
        .thenReturn(CompletableFuture.completedFuture(null));
    PaymentKafkaProperties properties =
        new PaymentKafkaProperties(
            true,
            new PaymentKafkaProperties.Topics(
                "ledgerlock.payments.completed",
                "ledgerlock.payments.failed",
                "ledgerlock.payments.refunded",
                "ledgerlock.payments.refund-lifecycle"));
    ObjectMapper mapper = new ObjectMapper();
    PaymentKafkaEventPublisher publisher =
        new PaymentKafkaEventPublisher(kafkaTemplate, properties, mapper, FIXED_CLOCK);

    UUID payerId = UUID.randomUUID();
    publisher.onCompleted(new PaymentCompletedEvent("LL-K-1", payerId));

    ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
    verify(kafkaTemplate)
        .send(eq("ledgerlock.payments.completed"), eq("LL-K-1"), payloadCaptor.capture());
    JsonNode json = mapper.readTree(payloadCaptor.getValue());
    assertEquals("PAYMENT_COMPLETED", json.get("eventType").asString());
    assertEquals("LL-K-1", json.get("paymentReference").asString());
    assertEquals(payerId.toString(), json.get("payerUserId").asString());

    publisher.onFailed(new PaymentFailedEvent("LL-K-2", payerId));
    verify(kafkaTemplate).send(eq("ledgerlock.payments.failed"), eq("LL-K-2"), anyString());

    publisher.onRefunded(new PaymentRefundedEvent("LL-K-3", payerId));
    verify(kafkaTemplate).send(eq("ledgerlock.payments.refunded"), eq("LL-K-3"), anyString());

    publisher.onRefundRequested(new PaymentRefundRequestedEvent("LL-K-4", payerId, "Wrong"));
    publisher.onRefundRejected(new PaymentRefundRejectedEvent("LL-K-5", payerId, "Valid bill"));
    verify(kafkaTemplate)
        .send(eq("ledgerlock.payments.refund-lifecycle"), eq("LL-K-4"), anyString());
    verify(kafkaTemplate)
        .send(eq("ledgerlock.payments.refund-lifecycle"), eq("LL-K-5"), anyString());

    when(kafkaTemplate.send(anyString(), anyString(), anyString()))
        .thenThrow(new IllegalStateException("Kafka unavailable"));
    assertDoesNotThrow(() -> publisher.onCompleted(new PaymentCompletedEvent("LL-K-ERR", payerId)));
  }
}
