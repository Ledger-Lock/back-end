package tech.eyadsharkawy.ledgerlock.notifications;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Externalized retry limits, backoff delays, and scheduler toggle for notifications. */
@ConfigurationProperties(prefix = "ledgerlock.notifications")
public record NotificationProperties(
    int maxAttempts,
    List<Duration> retryDelays,
    boolean retrySchedulerEnabled,
    Duration retryPollInterval) {

  /** Validates notification retry configuration invariants. */
  public NotificationProperties {
    if (maxAttempts <= 0) {
      throw new IllegalArgumentException("maxAttempts must be positive");
    }
    retryDelays = retryDelays == null ? List.of() : List.copyOf(retryDelays);
    if (retryDelays.isEmpty()) {
      throw new IllegalArgumentException("retryDelays must contain at least one entry");
    }
    for (Duration delay : retryDelays) {
      Objects.requireNonNull(delay, "retryDelays must not contain null entries");
      if (delay.isNegative() || delay.isZero()) {
        throw new IllegalArgumentException("retryDelays entries must be positive");
      }
    }
    Objects.requireNonNull(retryPollInterval, "retryPollInterval must not be null");
    if (retryPollInterval.isNegative() || retryPollInterval.isZero()) {
      throw new IllegalArgumentException("retryPollInterval must be positive");
    }
  }

  /** Returns the configured backoff delay for a 1-based failed attempt number. */
  public Duration delayForAttempt(int attemptNumber) {
    if (attemptNumber <= 0) {
      throw new IllegalArgumentException("attemptNumber must be positive");
    }
    int index = Math.min(attemptNumber - 1, retryDelays.size() - 1);
    return retryDelays.get(index);
  }
}
