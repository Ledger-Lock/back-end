package tech.eyadsharkawy.ledgerlock.notifications;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

/** Public DTOs exposed by the notifications module. */
public final class NotificationDtos {

  private NotificationDtos() {}

  /** Read-only view of a persisted notification delivery record. */
  @Schema(description = "Persisted SMS or push notification delivery record.")
  public record NotificationView(
      @Schema(description = "Notification UUID") UUID id,
      @Schema(description = "Target customer UUID") UUID userId,
      @Schema(description = "Payment reference", example = "LL-20261217-0001")
          String paymentReference,
      @Schema(description = "Triggering domain event type", example = "PAYMENT_COMPLETED")
          String eventType,
      @Schema(description = "Delivery channel") NotificationChannel channel,
      @Schema(description = "Current delivery status") NotificationStatus status,
      @Schema(description = "Number of delivery attempts made") int attemptCount,
      @Schema(description = "Next scheduled retry timestamp when status is PENDING")
          Instant nextRetryAt,
      @Schema(description = "Last gateway failure reason when a delivery failed") String lastError,
      @Schema(description = "Rendered notification message body") String payload,
      @Schema(description = "UTC creation timestamp") Instant createdAt,
      @Schema(description = "UTC last update timestamp") Instant updatedAt) {}
}
