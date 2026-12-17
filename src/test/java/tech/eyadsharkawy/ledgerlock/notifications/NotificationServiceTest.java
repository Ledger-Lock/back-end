package tech.eyadsharkawy.ledgerlock.notifications;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tech.eyadsharkawy.ledgerlock.notifications.NotificationDtos.NotificationView;

class NotificationServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-17T14:30:00Z");
  private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  @Test
  void createsSmsAndPushNotificationsIdempotentlyAndMarksSentOnSuccess() {
    NotificationRepository repository = mock(NotificationRepository.class);
    NotificationDispatcher smsDispatcher = mock(NotificationDispatcher.class);
    NotificationDispatcher pushDispatcher = mock(NotificationDispatcher.class);
    when(smsDispatcher.channel()).thenReturn(NotificationChannel.SMS);
    when(pushDispatcher.channel()).thenReturn(NotificationChannel.PUSH);

    NotificationService service =
        new NotificationService(
            repository, List.of(smsDispatcher, pushDispatcher), defaultProperties(), FIXED_CLOCK);

    UUID userId = UUID.randomUUID();
    when(repository.existsByPaymentReferenceAndEventTypeAndChannel(
            "LL-N-1", "PAYMENT_COMPLETED", NotificationChannel.SMS))
        .thenReturn(false)
        .thenReturn(true);
    when(repository.existsByPaymentReferenceAndEventTypeAndChannel(
            "LL-N-1", "PAYMENT_COMPLETED", NotificationChannel.PUSH))
        .thenReturn(false)
        .thenReturn(true);

    NotificationEntity smsEntity =
        NotificationEntity.create(
            userId,
            "LL-N-1",
            "PAYMENT_COMPLETED",
            NotificationChannel.SMS,
            "Payment LL-N-1 completed",
            NOW);
    NotificationEntity pushEntity =
        NotificationEntity.create(
            userId,
            "LL-N-1",
            "PAYMENT_COMPLETED",
            NotificationChannel.PUSH,
            "Payment LL-N-1 completed",
            NOW);
    when(repository.saveAndFlush(any(NotificationEntity.class))).thenReturn(smsEntity, pushEntity);
    when(repository.findById(smsEntity.id())).thenReturn(Optional.of(smsEntity));
    when(repository.findById(pushEntity.id())).thenReturn(Optional.of(pushEntity));
    when(repository.findByPaymentReferenceOrderByCreatedAtAsc("LL-N-1"))
        .thenReturn(List.of(smsEntity, pushEntity));

    service.handlePaymentEvent(userId, "LL-N-1", "PAYMENT_COMPLETED", "Payment LL-N-1 completed");
    service.handlePaymentEvent(userId, "LL-N-1", "PAYMENT_COMPLETED", "Payment LL-N-1 completed");

    verify(smsDispatcher, times(1)).send(any());
    verify(pushDispatcher, times(1)).send(any());
    assertEquals(NotificationStatus.SENT, smsEntity.status());
    assertEquals(1, smsEntity.attemptCount());

    List<NotificationView> views = service.findByPaymentReference("LL-N-1");
    assertEquals(2, views.size());
  }

  @Test
  void retriesFailedNotificationUpToThreeTimesBeforeMarkingUndelivered() {
    NotificationRepository repository = mock(NotificationRepository.class);
    NotificationDispatcher smsDispatcher = mock(NotificationDispatcher.class);
    when(smsDispatcher.channel()).thenReturn(NotificationChannel.SMS);
    doThrow(new IllegalStateException("SMS gateway down")).when(smsDispatcher).send(any());

    NotificationService service =
        new NotificationService(
            repository, List.of(smsDispatcher), defaultProperties(), FIXED_CLOCK);

    NotificationEntity smsEntity =
        NotificationEntity.create(
            UUID.randomUUID(),
            "LL-N-RETRY",
            "PAYMENT_COMPLETED",
            NotificationChannel.SMS,
            "Receipt",
            NOW);
    when(repository.findById(smsEntity.id())).thenReturn(Optional.of(smsEntity));

    service.dispatchNotification(smsEntity.id());
    assertEquals(NotificationStatus.PENDING, smsEntity.status());
    assertEquals(1, smsEntity.attemptCount());
    assertEquals(NOW.plus(Duration.ofMinutes(1)), smsEntity.nextRetryAt());

    service.dispatchNotification(smsEntity.id());
    assertEquals(NotificationStatus.PENDING, smsEntity.status());
    assertEquals(2, smsEntity.attemptCount());
    assertEquals(NOW.plus(Duration.ofMinutes(5)), smsEntity.nextRetryAt());

    service.dispatchNotification(smsEntity.id());
    assertEquals(NotificationStatus.UNDELIVERED, smsEntity.status());
    assertEquals(3, smsEntity.attemptCount());
    assertNull(smsEntity.nextRetryAt());
  }

  private static NotificationProperties defaultProperties() {
    return new NotificationProperties(
        3,
        List.of(Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(15)),
        true,
        Duration.ofSeconds(30));
  }
}
