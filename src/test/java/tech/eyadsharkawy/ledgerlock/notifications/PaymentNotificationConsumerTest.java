package tech.eyadsharkawy.ledgerlock.notifications;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import tools.jackson.databind.ObjectMapper;

class PaymentNotificationConsumerTest {

  private static final Instant NOW = Instant.parse("2026-12-17T14:45:00Z");
  private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  @Test
  void consumesKafkaEventPayloadAndTriggersNotificationDispatch() {
    NotificationService notificationService = mock(NotificationService.class);
    PaymentNotificationConsumer consumer =
        new PaymentNotificationConsumer(notificationService, new ObjectMapper());
    UUID payerId = UUID.randomUUID();

    String json =
        """
        {"eventType":"PAYMENT_FAILED","paymentReference":"LL-CONS-1","payerUserId":"%s","reason":"Biller refused","occurredAt":"2026-12-17T14:45:00Z"}
        """
            .formatted(payerId);

    consumer.onPaymentEvent(json);

    verify(notificationService)
        .handlePaymentEvent(
            payerId, "LL-CONS-1", "PAYMENT_FAILED", "Payment LL-CONS-1 failed: Biller refused");
    assertNull(MDC.get("paymentReference"));
  }

  @Test
  void schedulerRetriesDuePendingNotifications() {
    NotificationRepository repository = mock(NotificationRepository.class);
    NotificationService notificationService = mock(NotificationService.class);
    NotificationEntity due =
        NotificationEntity.create(
            UUID.randomUUID(),
            "LL-DUE-1",
            "PAYMENT_COMPLETED",
            NotificationChannel.SMS,
            "Receipt",
            NOW.minusSeconds(120));
    due.recordFailure("Gateway timeout", 3, NOW.minusSeconds(10), NOW.minusSeconds(60));

    when(repository.findByStatusAndNextRetryAtLessThanEqualOrderByNextRetryAtAsc(
            NotificationStatus.PENDING, NOW))
        .thenReturn(List.of(due));

    NotificationRetryScheduler scheduler =
        new NotificationRetryScheduler(repository, notificationService, FIXED_CLOCK);
    int processed = scheduler.retryDueNotifications();

    assertEquals(1, processed);
    verify(notificationService).dispatchNotification(due.id());
  }

  @Test
  void validatesNotificationPropertiesInvariants() {
    NotificationProperties props =
        new NotificationProperties(
            3,
            List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15)),
            true,
            Duration.ofSeconds(30));
    assertEquals(Duration.ofMinutes(1), props.delayForAttempt(1));
    assertEquals(Duration.ofMinutes(5), props.delayForAttempt(2));
    assertEquals(Duration.ofMinutes(15), props.delayForAttempt(3));
  }
}
