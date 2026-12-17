package tech.eyadsharkawy.ledgerlock.notifications;

import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Simulated mobile push notification dispatcher. */
@Component
public class SimulatedPushDispatcher implements NotificationDispatcher {

  private static final Logger log = LoggerFactory.getLogger(SimulatedPushDispatcher.class);

  private final AtomicBoolean simulateOutage = new AtomicBoolean(false);

  @Override
  public NotificationChannel channel() {
    return NotificationChannel.PUSH;
  }

  @Override
  public void send(DispatchPayload message) {
    if (simulateOutage.get()) {
      throw new IllegalStateException("Simulated Push gateway outage");
    }
    log.info(
        "Dispatched PUSH notification {} for user {} ({}): {}",
        message.notificationId(),
        message.userId(),
        message.eventType(),
        message.body());
  }

  /** Enables or clears simulated push gateway failures for tests. */
  public void setSimulateOutage(boolean outage) {
    simulateOutage.set(outage);
  }
}
