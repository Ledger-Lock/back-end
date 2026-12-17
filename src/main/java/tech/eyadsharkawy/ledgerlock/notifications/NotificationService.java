package tech.eyadsharkawy.ledgerlock.notifications;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tech.eyadsharkawy.ledgerlock.notifications.NotificationDispatcher.DispatchPayload;
import tech.eyadsharkawy.ledgerlock.notifications.NotificationDtos.NotificationView;

/** Persists and dispatches SMS and Push payment notifications with bounded retries. */
@Service
public class NotificationService {

  private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
  private static final List<NotificationChannel> DEFAULT_CHANNELS =
      List.of(NotificationChannel.SMS, NotificationChannel.PUSH);

  private final NotificationRepository repository;
  private final Map<NotificationChannel, NotificationDispatcher> dispatchers;
  private final NotificationProperties properties;
  private final Clock clock;

  NotificationService(
      NotificationRepository repository,
      List<NotificationDispatcher> dispatcherList,
      NotificationProperties properties,
      Clock clock) {
    this.repository = repository;
    Map<NotificationChannel, NotificationDispatcher> map = new EnumMap<>(NotificationChannel.class);
    for (NotificationDispatcher dispatcher : dispatcherList) {
      map.put(dispatcher.channel(), dispatcher);
    }
    this.dispatchers = Map.copyOf(map);
    this.properties = properties;
    this.clock = clock;
  }

  /** Creates SMS and PUSH notifications idempotently and executes initial delivery attempt. */
  @Transactional
  public void handlePaymentEvent(
      UUID userId, String paymentReference, String eventType, String payload) {
    Objects.requireNonNull(userId, "userId must not be null");
    requireText(paymentReference, "paymentReference");
    requireText(eventType, "eventType");
    requireText(payload, "payload");

    Instant now = Instant.now(clock);
    for (NotificationChannel channel : DEFAULT_CHANNELS) {
      if (!repository.existsByPaymentReferenceAndEventTypeAndChannel(
          paymentReference, eventType, channel)) {
        try {
          NotificationEntity saved =
              repository.saveAndFlush(
                  NotificationEntity.create(
                      userId, paymentReference, eventType, channel, payload, now));
          dispatchEntity(saved);
        } catch (DataIntegrityViolationException ex) {
          log.debug(
              "Duplicate notification skipped for {} ({}/{})",
              paymentReference,
              eventType,
              channel,
              ex);
        }
      }
    }
  }

  /** Attempts one delivery for a pending notification, scheduling retry or UNDELIVERED. */
  @Transactional
  public void dispatchNotification(UUID notificationId) {
    NotificationEntity entity = repository.findById(notificationId).orElse(null);
    dispatchEntity(entity);
  }

  private void dispatchEntity(NotificationEntity entity) {
    if (entity == null || entity.status() != NotificationStatus.PENDING) {
      return;
    }
    Instant now = Instant.now(clock);
    NotificationDispatcher dispatcher = dispatchers.get(entity.channel());
    if (dispatcher == null) {
      entity.recordFailure(
          "No dispatcher configured for channel " + entity.channel(),
          properties.maxAttempts(),
          null,
          now);
      repository.save(entity);
      return;
    }
    try {
      dispatcher.send(
          new DispatchPayload(
              entity.id(),
              entity.userId(),
              entity.paymentReference(),
              entity.eventType(),
              entity.payload()));
      entity.markSent(now);
    } catch (RuntimeException ex) {
      int nextAttemptNumber = entity.attemptCount() + 1;
      Duration delay = properties.delayForAttempt(nextAttemptNumber);
      entity.recordFailure(ex.getMessage(), properties.maxAttempts(), now.plus(delay), now);
      log.warn(
          "Notification {} ({} for {}) attempt {}/{} failed: {}",
          entity.id(),
          entity.channel(),
          entity.paymentReference(),
          entity.attemptCount(),
          properties.maxAttempts(),
          ex.getMessage());
    }
    repository.save(entity);
  }

  /** Lists persisted notification records for a payment reference in chronological order. */
  @Transactional(readOnly = true)
  public List<NotificationView> findByPaymentReference(String paymentReference) {
    requireText(paymentReference, "paymentReference");
    return repository.findByPaymentReferenceOrderByCreatedAtAsc(paymentReference).stream()
        .map(NotificationEntity::toView)
        .toList();
  }

  private static void requireText(String value, String name) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(name + " must not be blank");
    }
  }
}
