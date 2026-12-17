package tech.eyadsharkawy.ledgerlock.notifications;

import java.util.UUID;

/** Channel-specific notification delivery strategy. */
public interface NotificationDispatcher {

  /** Returns the channel served by this dispatcher. */
  NotificationChannel channel();

  /** Attempts to deliver one notification message; throws on transient gateway failure. */
  void send(DispatchPayload message);

  /** Immutable message passed to a channel dispatcher. */
  record DispatchPayload(
      UUID notificationId, UUID userId, String paymentReference, String eventType, String body) {}
}
