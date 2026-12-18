package tech.eyadsharkawy.ledgerlock.notifications;

import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Simulated email gateway dispatcher with controllable outage flag for reliability testing. */
@Component
public class SimulatedEmailDispatcher implements NotificationDispatcher {

  private static final Logger log = LoggerFactory.getLogger(SimulatedEmailDispatcher.class);

  private final AtomicBoolean simulateOutage = new AtomicBoolean(false);

  @Override
  public NotificationChannel channel() {
    return NotificationChannel.EMAIL;
  }

  @Override
  public void send(DispatchPayload message) {
    if (simulateOutage.get()) {
      throw new IllegalStateException("Simulated Email gateway outage");
    }
    log.info(
        "Dispatched EMAIL notification {} for user {} ({}): {}",
        message.notificationId(),
        message.userId(),
        message.eventType(),
        message.body());
  }

  /** Enables or clears simulated email gateway failures for tests. */
  public void setSimulateOutage(boolean outage) {
    simulateOutage.set(outage);
  }
}
