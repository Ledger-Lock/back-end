package tech.eyadsharkawy.ledgerlock.notifications;

import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Simulated SMS gateway dispatcher with controllable outage flag for reliability testing. */
@Component
public class SimulatedSmsDispatcher implements NotificationDispatcher {

  private static final Logger log = LoggerFactory.getLogger(SimulatedSmsDispatcher.class);

  private final AtomicBoolean simulateOutage = new AtomicBoolean(false);

  @Override
  public NotificationChannel channel() {
    return NotificationChannel.SMS;
  }

  @Override
  public void send(DispatchPayload message) {
    if (simulateOutage.get()) {
      throw new IllegalStateException("Simulated SMS gateway outage");
    }
    log.info(
        "Dispatched SMS notification {} for user {} ({}): {}",
        message.notificationId(),
        message.userId(),
        message.eventType(),
        message.body());
  }

  /** Enables or clears simulated SMS gateway failures for tests. */
  public void setSimulateOutage(boolean outage) {
    simulateOutage.set(outage);
  }
}
