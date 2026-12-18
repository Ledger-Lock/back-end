package tech.eyadsharkawy.ledgerlock.notifications;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.data.domain.Persistable;
import tech.eyadsharkawy.ledgerlock.notifications.NotificationDtos.NotificationView;

@Entity
@Table(name = "notifications")
class NotificationEntity implements Persistable<UUID> {

  private static final int ERROR_MAX_LENGTH = 500;
  private static final int PAYLOAD_MAX_LENGTH = 1000;

  @Id private UUID id;

  @Column(name = "user_id", nullable = false, updatable = false)
  private UUID userId;

  @Column(name = "payment_reference", nullable = false, updatable = false, length = 64)
  private String paymentReference;

  @Column(name = "event_type", nullable = false, updatable = false, length = 32)
  private String eventType;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, updatable = false, length = 16)
  private NotificationChannel channel;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 16)
  private NotificationStatus status;

  @Column(name = "attempt_count", nullable = false)
  private int attemptCount;

  @Column(name = "next_retry_at")
  private Instant nextRetryAt;

  @Column(name = "last_error", length = ERROR_MAX_LENGTH)
  private String lastError;

  @Column(nullable = false, length = PAYLOAD_MAX_LENGTH)
  private String payload;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Transient private boolean isNew = false;

  protected NotificationEntity() {}

  static NotificationEntity create(
      UUID userId,
      String paymentReference,
      String eventType,
      NotificationChannel channel,
      String payload,
      Instant now) {
    NotificationEntity entity = new NotificationEntity();
    entity.id = UUID.randomUUID();
    entity.userId = userId;
    entity.paymentReference = paymentReference;
    entity.eventType = eventType;
    entity.channel = channel;
    entity.status = NotificationStatus.PENDING;
    entity.attemptCount = 0;
    entity.payload = truncate(payload, PAYLOAD_MAX_LENGTH);
    Instant ts = now.truncatedTo(ChronoUnit.MICROS);
    entity.createdAt = ts;
    entity.updatedAt = ts;
    entity.isNew = true;
    return entity;
  }

  @Override
  public UUID getId() {
    return id;
  }

  @Override
  public boolean isNew() {
    return isNew;
  }

  @PostLoad
  @PostPersist
  void markNotNew() {
    this.isNew = false;
  }

  UUID id() {
    return id;
  }

  UUID userId() {
    return userId;
  }

  String paymentReference() {
    return paymentReference;
  }

  String eventType() {
    return eventType;
  }

  NotificationChannel channel() {
    return channel;
  }

  NotificationStatus status() {
    return status;
  }

  int attemptCount() {
    return attemptCount;
  }

  Instant nextRetryAt() {
    return nextRetryAt;
  }

  String payload() {
    return payload;
  }

  void markSent(Instant now) {
    this.attemptCount++;
    this.status = NotificationStatus.SENT;
    this.nextRetryAt = null;
    this.lastError = null;
    this.updatedAt = now.truncatedTo(ChronoUnit.MICROS);
  }

  void recordFailure(String error, int maxAttempts, Instant nextRetryAt, Instant now) {
    this.attemptCount++;
    this.lastError = truncate(error, ERROR_MAX_LENGTH);
    if (this.attemptCount >= maxAttempts) {
      this.status = NotificationStatus.UNDELIVERED;
      this.nextRetryAt = null;
    } else {
      this.status = NotificationStatus.PENDING;
      this.nextRetryAt = nextRetryAt == null ? null : nextRetryAt.truncatedTo(ChronoUnit.MICROS);
    }
    this.updatedAt = now.truncatedTo(ChronoUnit.MICROS);
  }

  NotificationView toView() {
    return new NotificationView(
        id,
        userId,
        paymentReference,
        eventType,
        channel,
        status,
        attemptCount,
        nextRetryAt,
        lastError,
        payload,
        createdAt,
        updatedAt);
  }

  private static String truncate(String value, int maxLength) {
    if (value == null) {
      return null;
    }
    return value.length() <= maxLength ? value : value.substring(0, maxLength);
  }
}
